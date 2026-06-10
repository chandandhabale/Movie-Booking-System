package com.cfs.bms.controller;

import com.cfs.bms.dto.BookingDto;
import com.cfs.bms.dto.BookingRequestDto;
import com.cfs.bms.service.BookingService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private static final Logger log = LoggerFactory.getLogger(BookingController.class);
    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<BookingDto> createBooking(@Valid @RequestBody BookingRequestDto bookingRequest) {
        log.info("POST /api/bookings - Creating new booking for user: {}", bookingRequest.getUserId());
        BookingDto createdBooking = bookingService.createBooking(bookingRequest);
        log.info("Booking created successfully with ID: {}", createdBooking.getId());
        return new ResponseEntity<>(createdBooking, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingDto> getBookingById(@PathVariable Long id) {
        log.info("GET /api/bookings/{} - Fetching booking by ID", id);
        BookingDto booking = bookingService.getBookingById(id);
        log.debug("Returning booking with number: {}", booking.getBookingNumber());
        return ResponseEntity.ok(booking);
    }

    @GetMapping("/number/{bookingNumber}")
    public ResponseEntity<BookingDto> getBookingByNumber(@PathVariable String bookingNumber) {
        log.info("GET /api/bookings/number/{} - Fetching booking by number", bookingNumber);
        BookingDto booking = bookingService.getBookingByNumber(bookingNumber);
        return ResponseEntity.ok(booking);
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<BookingDto>> getBookingsByUser(@PathVariable Long userId) {
        log.info("GET /api/bookings/user/{} - Fetching all bookings for user", userId);
        List<BookingDto> bookings = bookingService.getBookingByUserId(userId);
        log.info("Returning {} bookings for user ID: {}", bookings.size(), userId);
        return ResponseEntity.ok(bookings);
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<BookingDto> cancelBooking(@PathVariable Long id) {
        log.info("PUT /api/bookings/{}/cancel - Canceling booking", id);
        BookingDto canceledBooking = bookingService.cancelBooking(id);
        log.info("Booking canceled successfully for ID: {}", id);
        return ResponseEntity.ok(canceledBooking);
    }

    @GetMapping("/show/{showId}")
    public ResponseEntity<List<BookingDto>> getBookingsByShow(@PathVariable Long showId) {
        log.info("GET /api/bookings/show/{} - Fetching all bookings for show", showId);
        List<BookingDto> bookings = bookingService.getBookingsByShowId(showId);
        log.info("Returning {} bookings for show ID: {}", bookings.size(), showId);
        return ResponseEntity.ok(bookings);
    }
}