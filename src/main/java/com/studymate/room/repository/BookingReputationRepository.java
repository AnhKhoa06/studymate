package com.studymate.room.repository;

import com.studymate.room.entity.BookingReputation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BookingReputationRepository extends JpaRepository<BookingReputation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM BookingReputation r WHERE r.userId = :userId")
    Optional<BookingReputation> findByUserIdForUpdate(@Param("userId") Long userId);
}
