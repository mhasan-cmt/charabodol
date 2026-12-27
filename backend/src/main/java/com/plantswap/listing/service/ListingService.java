package com.plantswap.listing.service;

import com.plantswap.area.domain.Area;
import com.plantswap.area.domain.PlantSpecies;
import com.plantswap.area.repository.AreaRepository;
import com.plantswap.area.repository.PlantSpeciesRepository;
import com.plantswap.common.ApiException;
import com.plantswap.common.PageResponse;
import com.plantswap.common.TextWarnings;
import com.plantswap.chat.service.ChatService;
import com.plantswap.deal.domain.DealEnums;
import com.plantswap.deal.repository.DealRepository;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingUnavailableEvent;
import org.springframework.context.ApplicationEventPublisher;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.listing.dto.CreateListingRequest;
import com.plantswap.listing.dto.ListingCard;
import com.plantswap.listing.dto.ListingDetail;
import com.plantswap.listing.dto.UpdateListingRequest;
import com.plantswap.listing.mapper.ListingMapper;
import com.plantswap.listing.repository.ListingRepository;
import com.plantswap.listing.repository.ListingSearch;
import com.plantswap.listing.service.ListingStateService.Actor;
import com.plantswap.moderation.SystemReports;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.repository.UserRepository;
import com.plantswap.user.service.UserService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Listing CRUD, publish/archive and browse. Photos live in {@link ListingImageService}. */
@Service
@Transactional
public class ListingService {

    static final int MAX_ACTIVE_PER_USER = 20; // PRODUCT_SPEC §4.2
    static final int MAX_DRAFTS_PER_USER = 20;
    static final int PRICE_REPEAT_THRESHOLD = 2; // EC12: 2nd priced listing within the window → auto-report
    static final Duration PRICE_WINDOW = Duration.ofDays(30);

    static final Set<Status> EDITABLE = EnumSet.of(Status.DRAFT, Status.ACTIVE); // EC09
    private static final Set<Status> PUBLIC = EnumSet.of(Status.ACTIVE, Status.RESERVED, Status.COMPLETED);

    private final ListingRepository listings;
    private final ListingSearch search;
    private final ListingStateService state;
    private final ListingMapper mapper;
    private final UserService users;
    private final AreaRepository areas;
    private final PlantSpeciesRepository species;
    private final SystemReports reports;
    private final StringRedisTemplate redis;
    private final UserRepository userRepository;
    private final DealRepository deals;
    private final ApplicationEventPublisher events;
    private final ChatService chat;

    public ListingService(ListingRepository listings, ListingSearch search, ListingStateService state,
            ListingMapper mapper, UserService users, AreaRepository areas, PlantSpeciesRepository species,
            SystemReports reports, StringRedisTemplate redis, UserRepository userRepository,
            DealRepository deals, ApplicationEventPublisher events, ChatService chat) {
        this.chat = chat;
        this.userRepository = userRepository;
        this.deals = deals;
        this.events = events;
        this.listings = listings;
        this.search = search;
        this.state = state;
        this.mapper = mapper;
        this.users = users;
        this.areas = areas;
        this.species = species;
        this.reports = reports;
        this.redis = redis;
    }

    // ---- owner actions ----

    public ListingDetail create(UUID userId, CreateListingRequest req) {
        User owner = users.current(userId);
        if (listings.countByOwnerIdAndStatusIn(owner.getId(), Set.of(Status.DRAFT)) >= MAX_DRAFTS_PER_USER) {
            throw new ApiException(HttpStatus.CONFLICT, "LISTING_LIMIT_REACHED");
        }
        Listing l = new Listing(owner, req.type());
        l.setTitle(req.title());
        l.setDescription(req.description());
        l.setSpecies(req.speciesId() == null ? null : species(req.speciesId()));
        l.setSpeciesText(req.speciesText());
        l.setSize(req.size());
        l.setPotIncluded(req.potIncluded());
        l.setCareLevel(req.careLevel());
        l.setLight(req.light());
        l.setArea(req.areaId() == null ? owner.getArea() : area(req.areaId()));
        l.setLookingFor(req.lookingFor());
        l.setOpenToOffers(req.openToOffers());
        l.setWantedSpecies(wanted(req.wantedSpeciesIds()));
        l.setPrice(req.price());
        setDelivery(l, Boolean.TRUE.equals(req.homeDelivery()), req.deliveryCharge());
        checkConsistent(l);
        return forOwner(listings.save(l));
    }

    public ListingDetail update(UUID userId, UUID listingId, UpdateListingRequest req) {
        Listing l = editable(userId, listingId);
        if (req.title() != null) l.setTitle(req.title());
        if (req.description() != null) l.setDescription(blankToNull(req.description()));
        if (req.speciesId() != null) l.setSpecies(req.speciesId() == 0 ? null : species(req.speciesId()));
        if (req.speciesText() != null) l.setSpeciesText(blankToNull(req.speciesText()));
        if (req.size() != null) l.setSize(req.size());
        if (req.potIncluded() != null) l.setPotIncluded(req.potIncluded());
        if (req.careLevel() != null) l.setCareLevel(req.careLevel());
        if (req.light() != null) l.setLight(req.light());
        if (req.areaId() != null) l.setArea(area(req.areaId()));
        if (req.lookingFor() != null) l.setLookingFor(blankToNull(req.lookingFor()));
        if (req.openToOffers() != null) l.setOpenToOffers(req.openToOffers());
        if (req.wantedSpeciesIds() != null) l.setWantedSpecies(wanted(req.wantedSpeciesIds()));
        if (req.price() != null) l.setPrice(req.price());
        if (req.homeDelivery() != null) setDelivery(l, req.homeDelivery(), req.deliveryCharge());
        checkConsistent(l);
        if (l.getStatus() == Status.ACTIVE) chat.listingUpdated(l); // EC09: tell everyone already talking about it
        return forOwner(l);
    }

    /** DRAFT → ACTIVE, or RESERVED → ACTIVE (re-publish after a disputed deal, EC06). */
    public ListingDetail publish(UUID userId, UUID listingId) {
        Listing l = lockedOwned(userId, listingId);
        long live = listings.countByOwnerIdAndStatusIn(l.getOwner().getId(), Set.of(Status.ACTIVE, Status.RESERVED));
        if (l.getStatus() == Status.DRAFT && live >= MAX_ACTIVE_PER_USER) {
            throw new ApiException(HttpStatus.CONFLICT, "LISTING_LIMIT_REACHED");
        }
        requireNoOpenDeal(l);
        boolean firstPublish = l.getStatus() == Status.DRAFT;
        state.transition(l, Status.ACTIVE, Actor.OWNER);
        if (firstPublish) reportRepeatedPricing(l);
        return forOwner(l);
    }

    public ListingDetail archive(UUID userId, UUID listingId) {
        Listing l = lockedOwned(userId, listingId);
        requireNoOpenDeal(l);
        state.transition(l, Status.ARCHIVED, Actor.OWNER);
        events.publishEvent(new ListingUnavailableEvent(l.getId())); // EC02: pending offers are declined
        return forOwner(l);
    }

    /** A RESERVED listing may only leave via its owner once its deal is over (disputed). */
    private void requireNoOpenDeal(Listing l) {
        if (l.getStatus() == Status.RESERVED && deals.existsInvolving(l.getId(), DealEnums.Status.OPEN)) {
            throw new ApiException(HttpStatus.CONFLICT, "LISTING_HAS_OPEN_DEAL");
        }
    }

    /** Row lock so publish/archive can't race a deal reserving the same listing (EC01). */
    private Listing lockedOwned(UUID userId, UUID listingId) {
        users.current(userId);
        Listing l = listings.lockByPublicId(listingId).orElseThrow(ListingService::notFound);
        requireOwner(l, userId);
        return l;
    }

    // ---- reads ----

    /** Public statuses are visible to anyone; drafts, archived and removed listings only to the owner. */
    public ListingDetail get(UUID listingId, UUID viewerId) {
        Listing l = listings.findByPublicId(listingId).orElseThrow(ListingService::notFound);
        boolean owner = viewerId != null && l.isOwnedBy(viewerId);
        if (owner) return forOwner(l);
        if (!PUBLIC.contains(l.getStatus())) throw notFound();
        if (l.getOwner().getStatus() != UserStatus.ACTIVE) throw notFound(); // EC07: suspended owner's plants are hidden
        if (l.getStatus() == Status.ACTIVE) listings.incrementViews(l.getId());
        return mapper.toDetail(l);
    }

    @Transactional(readOnly = true)
    public PageResponse<ListingCard> browse(ListingSearch.Criteria criteria, int page, int size) {
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        ListingSearch.Result result = search.search(criteria, pageNo, pageSize);
        Map<Long, Listing> byId = listings.findByIdIn(result.ids()).stream()
                .collect(Collectors.toMap(Listing::getId, Function.identity()));
        List<ListingCard> cards = mapper.toCards(result.ids().stream().map(byId::get).toList());
        return new PageResponse<>(cards, pageNo, pageSize, result.total());
    }

    /** For hiding blocked users' listings from a signed-in viewer (EC14); null if unknown. */
    @Transactional(readOnly = true)
    public Long internalUserId(UUID publicId) {
        return userRepository.findByPublicId(publicId).map(User::getId).orElse(null);
    }

    /** A public profile's ACTIVE listings; suspended or unknown users → 404. */
    @Transactional(readOnly = true)
    public PageResponse<ListingCard> byUser(UUID publicId, int page, int size) {
        User owner = userRepository.findByPublicId(publicId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(ListingService::notFound);
        var criteria = new ListingSearch.Criteria(null, null, null, null, null, null, false, null, owner.getId(), null);
        return browse(criteria, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<ListingCard> mine(UUID userId, Status status, int page, int size) {
        User owner = users.current(userId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        Set<Status> statuses = status == null ? EnumSet.allOf(Status.class) : EnumSet.of(status);
        var result = listings.findByOwnerIdAndStatusInOrderByUpdatedAtDesc(
                owner.getId(), statuses, PageRequest.of(pageNo, pageSize));
        return new PageResponse<>(mapper.toCards(result.getContent()), pageNo, pageSize, result.getTotalElements());
    }

    // ---- shared with ListingImageService ----

    public Listing editable(UUID userId, UUID listingId) {
        Listing l = owned(userId, listingId);
        requireEditable(l);
        return l;
    }

    static void requireEditable(Listing l) {
        if (!EDITABLE.contains(l.getStatus())) throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_EDITABLE");
    }

    static void requireOwner(Listing l, UUID userId) {
        if (!l.isOwnedBy(userId)) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    public ListingDetail forOwner(Listing l) {
        List<String> warnings = new ArrayList<>(TextWarnings.check(l.getTitle(), l.getDescription(), l.getLookingFor()));
        if (l.getType() == Type.SELL) warnings.remove(TextWarnings.PRICE_MENTIONED); // a sale is meant to have a price
        return mapper.toDetail(l).withWarnings(warnings);
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    // ---- helpers ----

    private Listing owned(UUID userId, UUID listingId) {
        users.current(userId); // suspended accounts can't act
        Listing l = listings.findByPublicId(listingId).orElseThrow(ListingService::notFound);
        requireOwner(l, userId);
        return l;
    }

    private static void setDelivery(Listing l, boolean homeDelivery, Integer charge) {
        if (homeDelivery && charge == null) throw new ApiException(HttpStatus.BAD_REQUEST, "LISTING_DELIVERY_CHARGE_REQUIRED");
        l.setDeliveryCharge(homeDelivery ? charge : null);
    }

    /**
     * Species: picked or typed. SWAP needs a want (open to offers, free text or species tags); GIVEAWAY
     * and SELL have none. SELL needs a price; the others never carry one.
     */
    private static void checkConsistent(Listing l) {
        if (l.getSpecies() == null && l.getSpeciesText() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LISTING_SPECIES_REQUIRED");
        }
        if (l.getType() != Type.SELL) l.setPrice(null);
        else if (l.getPrice() == null) throw new ApiException(HttpStatus.BAD_REQUEST, "LISTING_PRICE_REQUIRED");
        if (l.getType() != Type.SWAP) {
            l.setLookingFor(null);
            l.setOpenToOffers(false);
            l.setWantedSpecies(Set.of());
        } else if (!l.isOpenToOffers() && l.getLookingFor() == null && l.getWantedSpecies().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LISTING_WANT_REQUIRED");
        }
    }

    /** EC12: a priced listing gets a warning; doing it again within the window also files a report. */
    private void reportRepeatedPricing(Listing l) {
        if (l.getType() == Type.SELL) return;
        if (!TextWarnings.check(l.getTitle(), l.getDescription()).contains(TextWarnings.PRICE_MENTIONED)) return;
        String key = "price-flag:" + l.getOwner().getId();
        redis.opsForValue().setIfAbsent(key, "0", PRICE_WINDOW);
        Long count = redis.opsForValue().increment(key);
        if (count != null && count >= PRICE_REPEAT_THRESHOLD) {
            reports.listing(l.getId(), "SPAM", "AUTO:PRICE_PATTERN");
        }
    }

    private Area area(Long id) {
        return areas.findById(id).filter(Area::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "AREA_INVALID"));
    }

    private PlantSpecies species(Long id) {
        return species.findById(id).filter(PlantSpecies::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SPECIES_INVALID"));
    }

    private Set<PlantSpecies> wanted(List<Long> ids) {
        if (ids == null) return Set.of();
        Set<PlantSpecies> found = new HashSet<>();
        for (Long id : new HashSet<>(ids)) found.add(species(id));
        return found;
    }

    private static String blankToNull(String s) {
        return s.isEmpty() ? null : s;
    }
}
