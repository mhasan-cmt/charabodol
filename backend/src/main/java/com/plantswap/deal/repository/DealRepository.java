package com.plantswap.deal.repository;

import com.plantswap.deal.domain.Deal;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DealRepository extends JpaRepository<Deal, Long> {

    Optional<Deal> findByPublicId(UUID publicId);

    boolean existsByTargetListingIdAndRequesterIdAndStatusIn(Long targetId, Long requesterId, Collection<Status> statuses);

    long countByRequesterIdAndTypeAndStatusIn(Long requesterId, Type type, Collection<Status> statuses);

    /** Deals where the listing is the target or the offered plant. */
    @Query("""
            select d from Deal d
            where (d.targetListing.id = :listingId or d.offeredListing.id = :listingId) and d.status in :statuses""")
    List<Deal> findInvolving(Long listingId, Collection<Status> statuses);

    @Query("""
            select count(d) > 0 from Deal d
            where (d.targetListing.id = :listingId or d.offeredListing.id = :listingId) and d.status in :statuses""")
    boolean existsInvolving(Long listingId, Collection<Status> statuses);

    List<Deal> findByTargetListingIdOrderByCreatedAtDesc(Long listingId);

    List<Deal> findByConversationIdOrderByCreatedAtDesc(Long conversationId);

    /** Open deals between two users, either side owning (EC14 block). */
    @Query("""
            select d from Deal d where d.status in :statuses
            and ((d.owner.id = :a and d.requester.id = :b) or (d.owner.id = :b and d.requester.id = :a))""")
    List<Deal> findBetween(Long a, Long b, Collection<Status> statuses);

    /** Open deals a user is part of, on either side (EC07 suspension, EC41 deletion). */
    @Query("select d from Deal d where d.status in :statuses and (d.owner.id = :userId or d.requester.id = :userId)")
    List<Deal> findForUser(Long userId, Collection<Status> statuses);

    Page<Deal> findByOwnerIdAndStatusInOrderByUpdatedAtDesc(Long userId, Collection<Status> statuses, Pageable page);

    Page<Deal> findByRequesterIdAndStatusInOrderByUpdatedAtDesc(Long userId, Collection<Status> statuses, Pageable page);

    @Query("""
            select d from Deal d where (d.owner.id = :userId or d.requester.id = :userId) and d.status in :statuses
            order by d.updatedAt desc""")
    Page<Deal> findForParticipant(Long userId, Collection<Status> statuses, Pageable page);

    // ---- expiry job candidates (re-checked under lock before acting, EC04) ----

    @Query("select d.id from Deal d where d.status in :statuses and d.expiresAt < :now")
    List<Long> findExpiredIds(Collection<Status> statuses, Instant now);

    /** SWAP deals where exactly one side confirmed receipt before {@code cutoff} (EC05). */
    @Query("""
            select d.id from Deal d where d.status = com.plantswap.deal.domain.DealEnums.Status.SCHEDULED
            and ((d.ownerConfirmedAt is not null and d.requesterConfirmedAt is null and d.ownerConfirmedAt < :cutoff)
              or (d.requesterConfirmedAt is not null and d.ownerConfirmedAt is null and d.requesterConfirmedAt < :cutoff))""")
    List<Long> findOneSidedConfirmedBefore(Instant cutoff);
}
