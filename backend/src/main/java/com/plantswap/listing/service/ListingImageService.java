package com.plantswap.listing.service;

import com.plantswap.common.ApiException;
import com.plantswap.common.image.ImageProcessor;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.common.storage.StorageService;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingImage;
import com.plantswap.listing.dto.ListingDetail;
import com.plantswap.listing.repository.ListingRepository;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Listing photos: ≤6, each re-encoded to a 1600px WebP + 400px thumbnail (EC17–EC19). */
@Service
public class ListingImageService {

    static final int MAX_IMAGES = 6;
    static final int FULL_SIDE = 1600;
    static final int THUMB_SIDE = 400;
    static final int UPLOADS_PER_HOUR = 60;

    private final ListingRepository listings;
    private final ListingService listingService;
    private final ImageProcessor images;
    private final StorageService storage;
    private final RateLimiter rateLimiter;
    private final TransactionTemplate tx;

    public ListingImageService(ListingRepository listings, ListingService listingService, ImageProcessor images,
            StorageService storage, RateLimiter rateLimiter, TransactionTemplate tx) {
        this.listings = listings;
        this.listingService = listingService;
        this.images = images;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
        this.tx = tx;
    }

    /**
     * Decoding runs outside any transaction, so a queued upload never holds a DB connection. The
     * photo cap is re-checked under a row lock; if the insert fails, the stored objects are removed
     * (EC20 — nothing is left orphaned by this flow).
     */
    public ListingDetail add(UUID userId, UUID listingId, byte[] upload) {
        rateLimiter.check("listing-image:" + userId, UPLOADS_PER_HOUR, Duration.ofHours(1));
        tx.executeWithoutResult(s -> checkRoom(listingService.editable(userId, listingId))); // fail fast
        ImageProcessor.Processed img = images.toWebpWithThumb(upload, FULL_SIDE, THUMB_SIDE);
        String base = "listings/" + listingId + "/" + UUID.randomUUID();
        String fullKey = base + ".webp";
        String thumbKey = base + "-thumb.webp";
        storage.put(fullKey, img.full(), "image/webp");
        storage.put(thumbKey, img.thumb(), "image/webp");
        try {
            return tx.execute(s -> {
                Listing l = lockedEditable(userId, listingId);
                checkRoom(l);
                l.addImage(fullKey, thumbKey, img.width(), img.height());
                listings.flush(); // assigns the new image id
                return listingService.forOwner(l);
            });
        } catch (RuntimeException e) {
            storage.deleteQuietly(fullKey);
            storage.deleteQuietly(thumbKey);
            throw e;
        }
    }

    public ListingDetail delete(UUID userId, UUID listingId, long imageId) {
        return tx.execute(s -> {
            Listing l = lockedEditable(userId, listingId);
            ListingImage image = l.getImages().stream().filter(i -> i.getId() == imageId).findFirst()
                    .orElseThrow(ListingService::notFound);
            if (l.getStatus() == Status.ACTIVE && l.getImages().size() == 1) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "LISTING_PHOTO_REQUIRED");
            }
            l.removeImage(image);
            l.reorderImages(l.getImages().stream().map(ListingImage::getId).toList()); // close the gap
            afterCommit(() -> {
                storage.deleteQuietly(image.getStorageKey());
                storage.deleteQuietly(image.getThumbKey());
            });
            return listingService.forOwner(l);
        });
    }

    public ListingDetail reorder(UUID userId, UUID listingId, List<Long> imageIds) {
        return tx.execute(s -> {
            Listing l = lockedEditable(userId, listingId);
            List<Long> current = l.getImages().stream().map(ListingImage::getId).toList();
            boolean permutation = imageIds.size() == current.size() && new HashSet<>(imageIds).equals(new HashSet<>(current));
            if (!permutation) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
            l.reorderImages(imageIds);
            return listingService.forOwner(l);
        });
    }

    private Listing lockedEditable(UUID userId, UUID listingId) {
        Listing l = listings.lockByPublicId(listingId).orElseThrow(ListingService::notFound);
        ListingService.requireOwner(l, userId);
        ListingService.requireEditable(l);
        return l;
    }

    private static void checkRoom(Listing l) {
        if (l.getImages().size() >= MAX_IMAGES) throw new ApiException(HttpStatus.CONFLICT, "LISTING_IMAGE_LIMIT");
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
