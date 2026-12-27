package com.plantswap.chat.repository;

import com.plantswap.chat.domain.Message;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MessageRepository extends JpaRepository<Message, Long> {

    /** Newest first; the caller reverses for display. */
    @Query("select m from Message m where m.conversation.id = :conversationId and m.id < :before order by m.id desc")
    List<Message> findBefore(Long conversationId, long before, Pageable page);

    /** EC23: everything after the client's last known id, oldest first. */
    @Query("select m from Message m where m.conversation.id = :conversationId and m.id > :after order by m.id asc")
    List<Message> findAfter(Long conversationId, long after, Pageable page);

    Optional<Message> findBySenderIdAndClientId(Long senderId, String clientId);

    Optional<Message> findFirstByConversationIdOrderByIdDesc(Long conversationId);
}
