package com.plantswap.chat.repository;

import com.plantswap.chat.domain.Conversation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByPublicId(UUID publicId);

    Optional<Conversation> findByListingIdAndUserAIdAndUserBId(Long listingId, Long userAId, Long userBId);

    List<Conversation> findByListingId(Long listingId);

    /** My conversations that have at least one message, most recent first. */
    @Query("""
            select c from Conversation c
            where (c.userA.id = :userId or c.userB.id = :userId) and c.lastMessageAt is not null
            order by c.lastMessageAt desc""")
    Page<Conversation> findForUser(Long userId, Pageable page);
}
