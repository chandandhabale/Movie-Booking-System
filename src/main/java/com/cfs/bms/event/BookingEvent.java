package com.cfs.bms.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BookingEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long bookingId;
    private String bookingNumber;
    private String eventType;   // BOOKING_CONFIRMED | BOOKING_CANCELLED

    // User info
    private Long userId;
    private String userEmail;
    private String userName;

    // Show info
    private String movieTitle;
    private String theaterName;
    private String theaterCity;
    private String screenName;
    private LocalDateTime showStartTime;

    // Seat info
    private List<String> seatNumbers;

    // Payment info
    private Double totalAmount;
    private String paymentMethod;
    private String transactionId;
    private String paymentStatus;

    private LocalDateTime eventTime;
}
