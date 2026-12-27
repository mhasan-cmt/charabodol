package com.plantswap.user.repository;

import com.plantswap.user.domain.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Callers pass {@code Normalize.email(...)}; the citext column makes the unique index case-insensitive too. */
    Optional<User> findByEmail(String email);

    Optional<User> findByPublicId(UUID publicId);
}
