package com.plantswap.listing.repository;

import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums.Status;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ListingRepository extends JpaRepository<Listing, Long> {

    Optional<Listing> findByPublicId(UUID publicId);

    /** Serialises image changes on one listing so the 6-photo cap holds under concurrent uploads. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Listing l where l.publicId = :publicId")
    Optional<Listing> lockByPublicId(UUID publicId);

    long countByOwnerIdAndStatusIn(Long ownerId, Collection<Status> statuses);

    Page<Listing> findByOwnerIdAndStatusInOrderByUpdatedAtDesc(Long ownerId, Collection<Status> statuses, Pageable page);

    List<Listing> findByIdIn(Collection<Long> ids);

    List<Listing> findByOwnerId(Long ownerId);

    @Modifying
    @Query(value = "UPDATE listings SET view_count = view_count + 1 WHERE id = :id", nativeQuery = true)
    void incrementViews(Long id);
}
