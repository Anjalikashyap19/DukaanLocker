package com.shoplocker.fssai.repository;

import com.shoplocker.fssai.entity.AccountSetupToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AccountSetupTokenRepository extends JpaRepository<AccountSetupToken, Long> {

    Optional<AccountSetupToken> findByTokenHash(String tokenHash);

    List<AccountSetupToken> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Modifying
    @Query("update AccountSetupToken t set t.consumedAt = :now "
            + "where t.userId = :userId and t.consumedAt is null")
    int consumeAllForUser(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("update AccountSetupToken t set t.consumedAt = :now "
            + "where t.tokenHash = :tokenHash and t.consumedAt is null")
    int consumeByHash(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);
}
