package com.eqomply.rbisimplify.digest;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DigestSubscriptionRepository extends JpaRepository<DigestSubscription, Long> {
    Optional<DigestSubscription> findByConfirmToken(String token);
    Optional<DigestSubscription> findByUnsubscribeToken(String token);
    List<DigestSubscription> findByStatusOrderById(DigestStatus status);
    long countByStatus(DigestStatus status);

    @Query("select s from DigestSubscription s where lower(s.email) = lower(:email)")
    List<DigestSubscription> findByAddress(@Param("email") String email);

    @Modifying
    @Query("delete from DigestSubscription s where s.status = :status and s.createdAt < :before")
    int deleteByStatusCreatedBefore(@Param("status") DigestStatus status, @Param("before") Instant before);

    /** Only this column, so a reader who stops the email while a run is sending stays stopped. */
    @Modifying
    @Query("update DigestSubscription s set s.lastSentAt = :at where s.id = :id")
    int markSent(@Param("id") Long id, @Param("at") Instant at);

    @Modifying
    @Query("delete from DigestSubscription s where s.status = :status")
    int deleteByStatus(@Param("status") DigestStatus status);
}
