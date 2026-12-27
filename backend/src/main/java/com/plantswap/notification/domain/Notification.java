package com.plantswap.notification.domain;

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
import java.util.Map;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One in-app notification. {@code type} + {@code payload} are translated by the client; no text is stored. */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", updatable = false)
    private User user;

    @Column(updatable = false)
    private String type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(updatable = false)
    private Map<String, String> payload;

    private Instant readAt;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    protected Notification() {}

    public Notification(User user, String type, Map<String, String> payload) {
        this.user = user;
        this.type = type;
        this.payload = Map.copyOf(payload);
    }

    public Long getId() { return id; }
    public String getType() { return type; }
    public Map<String, String> getPayload() { return payload == null ? Map.of() : payload; }
    public Instant getReadAt() { return readAt; }
    public Instant getCreatedAt() { return createdAt; }
}
