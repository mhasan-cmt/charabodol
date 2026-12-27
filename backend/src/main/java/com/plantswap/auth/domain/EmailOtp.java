package com.plantswap.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "email_otps")
public class EmailOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String codeHash;

    @Enumerated(EnumType.STRING)
    private OtpPurpose purpose;

    private Instant expiresAt;
    private int attempts;
    private Instant usedAt;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    protected EmailOtp() {}

    public EmailOtp(Long userId, String codeHash, OtpPurpose purpose, Instant expiresAt) {
        this.userId = userId;
        this.codeHash = codeHash;
        this.purpose = purpose;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public String getCodeHash() { return codeHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
}
