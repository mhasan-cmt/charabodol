package com.plantswap.notification.repository;

import com.plantswap.notification.domain.Notification;
import java.time.Instant;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserIdOrderByIdDesc(Long userId, Pageable page);

    long countByUserIdAndReadAtIsNull(Long userId);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(Long userId, Instant now);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user.id = :userId and n.readAt is null and n.id in :ids")
    int markRead(Long userId, Collection<Long> ids, Instant now);

    /** Has this deal already produced a notification of this type? (once-only reminders, EC05) */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM notifications WHERE type = :type AND payload ->> 'dealId' = :dealId)",
            nativeQuery = true)
    boolean existsForDeal(String type, String dealId);
}
