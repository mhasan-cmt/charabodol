package com.plantswap.user.domain;

import com.plantswap.area.domain.Area;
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
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @Column(columnDefinition = "citext", nullable = false, updatable = false)
    private String email;

    private String passwordHash;
    private String displayName;
    private String avatarKey;
    private String bio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "area_id")
    private Area area;

    private String phone;
    private String locale;

    @Enumerated(EnumType.STRING)
    private Role role = Role.USER;

    @Enumerated(EnumType.STRING)
    private UserStatus status = UserStatus.ACTIVE;

    private Instant emailVerifiedAt;
    private Instant lastSeenAt;

    @Column(updatable = false)
    private String signupIp;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected User() {}

    public User(String email, String passwordHash, String displayName, Area area, String locale, String signupIp) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.area = area;
        this.locale = locale;
        this.signupIp = signupIp;
    }

    public boolean isEmailVerified() { return emailVerifiedAt != null; }

    public void markEmailVerified(Instant at) {
        if (emailVerifiedAt == null) emailVerifiedAt = at;
    }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public String getAvatarKey() { return avatarKey; }
    public String getBio() { return bio; }
    public Area getArea() { return area; }
    public String getPhone() { return phone; }
    public String getLocale() { return locale; }
    public Role getRole() { return role; }
    public UserStatus getStatus() { return status; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setAvatarKey(String avatarKey) { this.avatarKey = avatarKey; }
    public void setBio(String bio) { this.bio = bio; }
    public void setArea(Area area) { this.area = area; }
    public void setPhone(String phone) { this.phone = phone; }
    public void setLocale(String locale) { this.locale = locale; }
    public void setStatus(UserStatus status) { this.status = status; }
}
