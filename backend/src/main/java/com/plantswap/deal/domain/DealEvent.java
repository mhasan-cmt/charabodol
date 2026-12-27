package com.plantswap.deal.domain;

import com.plantswap.deal.domain.DealEnums.Status;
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

/** Append-only audit/timeline row; one per transition (and per handover proposal). */
@Entity
@Immutable
@Table(name = "deal_events")
public class DealEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "deal_id")
    private Deal deal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    @Enumerated(EnumType.STRING)
    private Status fromStatus;

    @Enumerated(EnumType.STRING)
    private Status toStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> payload;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    protected DealEvent() {}

    public DealEvent(Deal deal, User actor, Status from, Status to, Map<String, String> payload) {
        this.deal = deal;
        this.actor = actor;
        this.fromStatus = from;
        this.toStatus = to;
        this.payload = payload == null || payload.isEmpty() ? null : Map.copyOf(payload);
    }

    public Long getId() { return id; }
    public User getActor() { return actor; }
    public Status getFromStatus() { return fromStatus; }
    public Status getToStatus() { return toStatus; }
    public Map<String, String> getPayload() { return payload == null ? Map.of() : payload; }
    public Instant getCreatedAt() { return createdAt; }
}
