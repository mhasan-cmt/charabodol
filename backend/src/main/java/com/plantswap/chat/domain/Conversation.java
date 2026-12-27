package com.plantswap.chat.domain;

import com.plantswap.listing.domain.Listing;
import com.plantswap.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** 1:1 chat about one listing. The pair is stored ordered (user_a.id < user_b.id) so it is unique. */
@Entity
@Table(name = "conversations")
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", updatable = false)
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_a_id", updatable = false)
    private User userA;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_b_id", updatable = false)
    private User userB;

    private Instant lastMessageAt;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    protected Conversation() {}

    public Conversation(Listing listing, User one, User other) {
        boolean oneFirst = one.getId() < other.getId();
        this.listing = listing;
        this.userA = oneFirst ? one : other;
        this.userB = oneFirst ? other : one;
    }

    public boolean hasParticipant(Long userId) {
        return userA.getId().equals(userId) || userB.getId().equals(userId);
    }

    /** The participant who isn't {@code userId}. */
    public User other(Long userId) {
        return userA.getId().equals(userId) ? userB : userA;
    }

    public void touch(Instant at) { this.lastMessageAt = at; }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public Listing getListing() { return listing; }
    public User getUserA() { return userA; }
    public User getUserB() { return userB; }
    public Instant getLastMessageAt() { return lastMessageAt; }
    public Instant getCreatedAt() { return createdAt; }
}
