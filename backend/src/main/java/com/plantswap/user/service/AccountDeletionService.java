package com.plantswap.user.service;

import com.plantswap.common.ApiException;
import com.plantswap.common.storage.StorageService;
import com.plantswap.deal.service.DealService;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums;
import com.plantswap.listing.repository.ListingRepository;
import com.plantswap.listing.service.ListingStateService;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.repository.UserRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * EC41: the user deletes their own account. Open deals end (counterparts are told), listings are
 * removed, every session ends and personal data is erased. The row stays as status DELETED with an
 * empty name so old messages, reviews and comments still render (clients show "deleted user").
 * Articles are deleted or kept anonymously, the user's choice.
 */
@Service
@Transactional
public class AccountDeletionService {

    @Schema(name = "DeleteAccountRequest")
    public record Request(@NotBlank @Size(max = 72) String password, boolean deleteArticles) {}

    private final UserService users;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final DealService deals;
    private final ListingRepository listings;
    private final ListingStateService listingState;
    private final StorageService storage;
    private final JdbcTemplate jdbc;

    public AccountDeletionService(UserService users, UserRepository userRepository, PasswordEncoder passwordEncoder,
            DealService deals, ListingRepository listings, ListingStateService listingState,
            StorageService storage, JdbcTemplate jdbc) {
        this.users = users;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.deals = deals;
        this.listings = listings;
        this.listingState = listingState;
        this.storage = storage;
        this.jdbc = jdbc;
    }

    public void delete(UUID userId, Request req) {
        User user = users.current(userId);
        // Re-check the password: a stolen access token alone must not be able to wipe an account.
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "AUTH_INVALID_CREDENTIALS");
        }
        String avatar = user.getAvatarKey();

        user.setStatus(UserStatus.DELETED); // first: nobody emails a deleted account about its own deals ending
        deals.endDealsOf(user.getId(), DealService.REASON_ACCOUNT_DELETED);
        for (Listing l : listings.findByOwnerId(user.getId())) {
            if (l.getStatus() != ListingEnums.Status.REMOVED) {
                listingState.transition(l, ListingEnums.Status.REMOVED, ListingStateService.Actor.SYSTEM);
            }
        }
        if (req.deleteArticles()) jdbc.update("DELETE FROM articles WHERE author_id = ?", user.getId());

        // Personal data. Email and signup IP are insert-only columns on the entity, so they go via SQL.
        user.setDisplayName("");
        user.setAvatarKey(null);
        user.setBio(null);
        user.setPhone(null);
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString())); // unguessable, never used
        userRepository.flush();
        jdbc.update("""
                UPDATE users SET email = 'deleted-' || public_id || '@deleted.invalid', signup_ip = NULL,
                       last_seen_at = NULL, email_verified_at = NULL WHERE id = ?""", user.getId());
        jdbc.update("DELETE FROM notifications WHERE user_id = ?", user.getId());
        jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ? OR blocked_id = ?", user.getId(), user.getId());
        jdbc.update("DELETE FROM email_otps WHERE user_id = ?", user.getId());
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", user.getId()); // every session ends

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.deleteQuietly(avatar);
            }
        });
    }
}
