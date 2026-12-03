package com.rubdev476.nextloot.user.infrastructure.persistence;

import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.UserType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * JPA Persistence Entity mapping the {@code users} and {@code user_roles} PostgreSQL tables.
 * Uses {@code @Getter/@Setter} (never {@code @Data} to avoid broken {@code equals/hashCode}
 * and lazy-collection triggers) and {@link FetchType#LAZY} for the role collection.
 * Isolated strictly inside {@code infrastructure/persistence/} and never exposed to REST clients.
 */
@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_users_oauth_provider", columnNames = {"oauth_provider", "oauth_provider_id"})
        }
)
@Getter
@Setter
@NoArgsConstructor
public class UserJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "oauth_provider", nullable = false, length = 30)
    private AuthProvider oauthProvider;

    @Column(name = "oauth_provider_id", nullable = false, length = 120)
    private String oauthProviderId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "email", nullable = false, unique = true, length = 160)
    private String email;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "avatar_customized", nullable = false)
    private boolean avatarCustomized;

    @Enumerated(EnumType.STRING)
    @Column(name = "user_type", nullable = false, length = 20)
    private UserType userType;

    @Column(name = "business_description", length = 300)
    private String businessDescription;

    @Column(name = "business_address", length = 180)
    private String businessAddress;

    @Column(name = "business_hours", length = 120)
    private String businessHours;

    @Column(name = "website_url", length = 255)
    private String websiteUrl;

    @Column(name = "verified", nullable = false)
    private boolean verified;

    @Column(name = "profile_completed", nullable = false)
    private boolean profileCompleted;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private Set<Role> roles = new HashSet<>();
}
