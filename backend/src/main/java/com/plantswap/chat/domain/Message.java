package com.plantswap.chat.domain;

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
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Messages are never edited. SYSTEM messages have no sender and a {@code systemCode} the client translates. */
@Entity
@Immutable
@Table(name = "messages")
public class Message {

    public enum Kind { TEXT, IMAGE, SYSTEM }

    public static final int MAX_BODY = 2000; // EC25

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id")
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id")
    private User sender;

    @Enumerated(EnumType.STRING)
    private Kind kind;

    private String body;
    private String imageKey;
    private String clientId;
    private String systemCode;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> systemPayload;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    /** Set by moderation (REMOVE_CONTENT); body and image are erased in the same update. */
    @Column(insertable = false, updatable = false)
    private Instant removedAt;

    protected Message() {}

    public static Message fromUser(Conversation c, User sender, Kind kind, String body, String imageKey, String clientId) {
        Message m = new Message();
        m.conversation = c;
        m.sender = sender;
        m.kind = kind;
        m.body = body;
        m.imageKey = imageKey;
        m.clientId = clientId;
        return m;
    }

    public static Message system(Conversation c, String code, Map<String, String> payload) {
        Message m = new Message();
        m.conversation = c;
        m.kind = Kind.SYSTEM;
        m.systemCode = code;
        m.systemPayload = payload == null || payload.isEmpty() ? null : Map.copyOf(payload);
        return m;
    }

    public Long getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public User getSender() { return sender; }
    public Kind getKind() { return kind; }
    public String getBody() { return body; }
    public String getImageKey() { return imageKey; }
    public String getClientId() { return clientId; }
    public String getSystemCode() { return systemCode; }
    public Map<String, String> getSystemPayload() { return systemPayload == null ? Map.of() : systemPayload; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRemovedAt() { return removedAt; }
}
