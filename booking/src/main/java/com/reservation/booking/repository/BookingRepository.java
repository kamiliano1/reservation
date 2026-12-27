package com.reservation.booking.repository;

import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
                    UPDATE Booking b
                    SET b.status = :newStatus, b.updatedAt = :now, b.version = b.version + 1
                    WHERE b.status = :oldStatus AND b.createdAt < :threshold
            """)
    int changeStatusOfCreatedBefore(
            @Param("newStatus") BookingStatus newStatus,
            @Param("now") Instant now,
            @Param("oldStatus") BookingStatus oldStatus,
            @Param("threshold") Instant threshold
    );

    @Query("""
            SELECT b from Booking b
            WHERE b.resourceId = :resourceId
                AND b.status IN :statuses
                AND b.startTime >= :from
                AND b.startTime < :to
            ORDER BY b.startTime
            """)
    List<Booking> findActiveInRange(
            @Param("resourceId") Long resourceId,
            @Param("statuses") List<BookingStatus> statuses,
            @Param("from") Instant from,
            @Param("to") Instant to
    );
}

