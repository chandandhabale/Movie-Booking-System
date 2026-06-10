package com.cfs.bms.controller;

import com.cfs.bms.dto.BookingDto;
import com.cfs.bms.dto.PaymentVerificationRequest;
import com.cfs.bms.dto.RazorpayOrderRequest;
import com.cfs.bms.dto.RazorpayOrderResponse;
import com.cfs.bms.payment.RazorpayPaymentService;
import com.razorpay.RazorpayException;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Razorpay Payment Flow:
 *
 *  POST /api/payments/create-order  → returns razorpayOrderId + pendingBookingId
 *  POST /api/payments/verify        → verifies signature, confirms booking, sends email
 *  POST /api/payments/failure       → releases seats, sends failure email
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
    private final RazorpayPaymentService paymentService;

    public PaymentController(RazorpayPaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * Step 1: Create Razorpay order. Client calls this before showing payment UI.
     */
    @PostMapping("/create-order")
    public ResponseEntity<RazorpayOrderResponse> createOrder(@Valid @RequestBody RazorpayOrderRequest request)
            throws RazorpayException {
        log.info("POST /api/payments/create-order user={} show={}", request.getUserId(), request.getShowId());
        RazorpayOrderResponse response = paymentService.createOrder(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Step 2: Verify Razorpay payment. Called after user completes payment on frontend.
     * On success: confirms booking + sends confirmation email via Kafka.
     */
    @PostMapping("/verify")
    public ResponseEntity<BookingDto> verifyPayment(@Valid @RequestBody PaymentVerificationRequest request) {
        log.info("POST /api/payments/verify orderId={} paymentId={}",
                request.getRazorpayOrderId(), request.getRazorpayPaymentId());
        BookingDto booking = paymentService.verifyAndConfirmPayment(request);
        return ResponseEntity.ok(booking);
    }

    /**
     * Step 3: Report payment failure. Releases locked seats + sends failure email via Kafka.
     */
    @PostMapping("/failure")
    public ResponseEntity<Map<String, String>> handleFailure(@RequestBody Map<String, String> payload) {
        String pendingBookingId = payload.get("pendingBookingId");
        String razorpayOrderId  = payload.get("razorpayOrderId");
        String reason           = payload.getOrDefault("reason", "Payment failed");

        log.warn("POST /api/payments/failure pendingBookingId={} reason={}", pendingBookingId, reason);
        paymentService.handlePaymentFailure(pendingBookingId, razorpayOrderId, reason);
        return ResponseEntity.ok(Map.of("message", "Seats released. Please try again."));
    }
}
