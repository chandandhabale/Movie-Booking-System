package com.cfs.bms.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private String razorpayOrderId;
    private String razorpayPaymentId;
    private String transactionId;
    private String eventType;   // PAYMENT_SUCCESS | PAYMENT_FAILED

    private Long bookingId;
    private String bookingNumber;

    private String userEmail;
    private String userName;

    private Double amount;
    private String currency;
    private String paymentMethod;
    private String failureReason;

    private LocalDateTime eventTime;
}
