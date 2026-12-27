package com.plantswap.deal.domain;

import com.plantswap.chat.domain.Conversation;
import com.plantswap.deal.domain.DealEnums.Action;
import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEnums.HandoverMethod;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Status only changes through {@code DealStateService}; the setters below are its tools. */
@Entity
@Table(name = "deals")
public class Deal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Type type;

    @Enumerated(EnumType.STRING)
    private Status status = Status.PROPOSED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_listing_id", updatable = false)
    private Listing targetListing;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offered_listing_id", updatable = false)
    private Listing offeredListing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", updatable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", updatable = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id")
    private Conversation conversation; // where the deal's system messages go
    private String message;
    private Integer price;            // SELL: the listing's price when the request was made
    private Integer deliveryCharge;   // null = pickup/meetup; else the charge when the request was made
    private String deliveryAddress;   // only with delivery; participants only
    private String declineReason;
    private String cancelReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Enumerated(EnumType.STRING)
    private HandoverMethod handoverMethod;

    private String handoverPlace;
    private Instant handoverAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handover_proposed_by")
    private User handoverProposedBy;

    private Instant handoverConfirmedAt;
    private Instant ownerConfirmedAt;
    private Instant requesterConfirmedAt;
    private Instant expiresAt;
    private Instant acceptedAt;
    private Instant completedAt;

    @Version
    private int version;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected Deal() {}

    public Deal(Listing target, Listing offered, User requester, String message, String deliveryAddress,
            Instant expiresAt) {
        this.type = target.getType();
        this.price = target.getPrice();
        if (deliveryAddress != null) {
            this.deliveryCharge = target.getDeliveryCharge();
            this.deliveryAddress = deliveryAddress;
        }
        this.targetListing = target;
        this.offeredListing = offered;
        this.owner = target.getOwner();
        this.requester = requester;
        this.message = message;
        this.expiresAt = expiresAt;
    }

    /** OWNER / REQUESTER for a participant, null for anyone else. */
    public Actor roleOf(UUID userPublicId) {
        if (owner.getPublicId().equals(userPublicId)) return Actor.OWNER;
        if (requester.getPublicId().equals(userPublicId)) return Actor.REQUESTER;
        return null;
    }

    public User participant(Actor role) {
        return role == Actor.OWNER ? owner : requester;
    }

    public boolean hasPendingHandover() {
        return handoverProposedBy != null && handoverConfirmedAt == null;
    }

    public Instant confirmedAt(Actor role) {
        return role == Actor.OWNER ? ownerConfirmedAt : requesterConfirmedAt;
    }

    /** SWAP: both sides confirmed. GIVEAWAY/SELL: the recipient (requester) confirmed. */
    public boolean receiptComplete() {
        return requesterConfirmedAt != null && (type != Type.SWAP || ownerConfirmedAt != null);
    }

    /** What {@code role} may do now. Mirrors STATE_MACHINES §2; the server re-checks every action anyway. */
    public Set<Action> allowedActions(Actor role) {
        Set<Action> actions = EnumSet.noneOf(Action.class);
        if (role == null || role == Actor.SYSTEM) return actions;
        boolean otherProposed = hasPendingHandover() && !handoverProposedBy.getId().equals(participant(role).getId());
        switch (status) {
            case PROPOSED -> {
                if (role == Actor.OWNER) actions.addAll(Set.of(Action.ACCEPT, Action.DECLINE));
                else actions.add(Action.WITHDRAW);
            }
            case ACCEPTED -> {
                actions.addAll(Set.of(Action.PROPOSE_HANDOVER, Action.CANCEL));
                if (otherProposed) actions.add(Action.CONFIRM_HANDOVER);
            }
            case SCHEDULED -> {
                actions.addAll(Set.of(Action.PROPOSE_HANDOVER, Action.CANCEL, Action.REPORT_PROBLEM));
                if (otherProposed) actions.add(Action.CONFIRM_HANDOVER);
                boolean mayConfirm = type == Type.SWAP || role == Actor.REQUESTER;
                if (mayConfirm && confirmedAt(role) == null) actions.add(Action.CONFIRM_RECEIVED);
            }
            default -> { }
        }
        return actions;
    }

    // ---- mutators used by DealStateService / DealService ----

    public void changeStatus(Status to) { this.status = to; }
    public void linkConversation(Conversation conversation) { this.conversation = conversation; }
    public void setDeclineReason(String reason) { this.declineReason = reason; }

    public void cancel(User by, String reason) {
        this.cancelledBy = by;
        this.cancelReason = reason;
    }

    public void accept(Instant now, Instant expiresAt) {
        this.acceptedAt = now;
        this.expiresAt = expiresAt;
    }

    public void complete(Instant now) { this.completedAt = now; }

    public void proposeHandover(User by, HandoverMethod method, String place, Instant at) {
        this.handoverProposedBy = by;
        this.handoverMethod = method;
        this.handoverPlace = place;
        this.handoverAt = at;
        this.handoverConfirmedAt = null;
    }

    public void confirmHandover(Instant now) { this.handoverConfirmedAt = now; }

    public void confirmReceived(Actor role, Instant now) {
        if (role == Actor.OWNER) ownerConfirmedAt = now;
        else requesterConfirmedAt = now;
    }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public Type getType() { return type; }
    public Status getStatus() { return status; }
    public Listing getTargetListing() { return targetListing; }
    public Listing getOfferedListing() { return offeredListing; }
    public User getOwner() { return owner; }
    public User getRequester() { return requester; }
    public Conversation getConversation() { return conversation; }
    public String getMessage() { return message; }
    public Integer getPrice() { return price; }
    public Integer getDeliveryCharge() { return deliveryCharge; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public String getDeclineReason() { return declineReason; }
    public String getCancelReason() { return cancelReason; }
    public User getCancelledBy() { return cancelledBy; }
    public HandoverMethod getHandoverMethod() { return handoverMethod; }
    public String getHandoverPlace() { return handoverPlace; }
    public Instant getHandoverAt() { return handoverAt; }
    public User getHandoverProposedBy() { return handoverProposedBy; }
    public Instant getHandoverConfirmedAt() { return handoverConfirmedAt; }
    public Instant getOwnerConfirmedAt() { return ownerConfirmedAt; }
    public Instant getRequesterConfirmedAt() { return requesterConfirmedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
