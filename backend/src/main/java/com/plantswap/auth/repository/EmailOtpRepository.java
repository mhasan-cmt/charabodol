package com.plantswap.auth.repository;

import com.plantswap.auth.domain.EmailOtp;
import com.plantswap.auth.domain.OtpPurpose;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EmailOtpRepository extends JpaRepository<EmailOtp, Long> {

    Optional<EmailOtp> findFirstByUserIdAndPurposeAndUsedAtIsNullOrderByIdDesc(Long userId, OtpPurpose purpose);

    /** EC40: issuing a new code kills every earlier unused one. */
    @Modifying
    @Query("update EmailOtp o set o.usedAt = :now where o.userId = :userId and o.purpose = :purpose and o.usedAt is null")
    int invalidateAll(Long userId, OtpPurpose purpose, Instant now);

    /** Returns 0 when the attempt budget is already spent. */
    @Modifying
    @Query("update EmailOtp o set o.attempts = o.attempts + 1 where o.id = :id and o.attempts < :max")
    int claimAttempt(Long id, int max);

    @Modifying
    @Query("update EmailOtp o set o.usedAt = :now where o.id = :id and o.usedAt is null")
    int markUsed(Long id, Instant now);
}
