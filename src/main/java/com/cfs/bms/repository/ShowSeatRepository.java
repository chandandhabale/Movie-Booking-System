package com.cfs.bms.repository;

import java.util.List;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.cfs.bms.model.Booking;
import com.cfs.bms.model.ShowSeat;
import com.cfs.bms.model.ShowSeatStatus;

@Repository
public interface ShowSeatRepository extends JpaRepository<ShowSeat, Long> {

    List<ShowSeat> findByShowIdAndStatus(Long showId, ShowSeatStatus status);

    // FIX: Batch query — fetch available seats for many shows in ONE query (fixes N+1 problem)
    List<ShowSeat> findByShowIdInAndStatus(List<Long> showIds, ShowSeatStatus status);

    List<ShowSeat> findByBooking(Booking booking);

    List<ShowSeat> findByBookingId(Long bookingId);

    // FIX: Pessimistic lock — prevents two users from booking the same seat at the same time
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ShowSeat s WHERE s.show.id = :showId AND s.seat.id IN :seatIds")
    List<ShowSeat> findByShowIdAndSeatIdInWithLock(
            @Param("showId") Long showId,
            @Param("seatIds") List<Long> seatIds);
}
