package com.cfs.bms.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RazorpayOrderResponse {
    private String razorpayOrderId;    // from Razorpay
    private String pendingBookingId;   // internal temp ID to track pending booking
    private Double amount;
    private String currency;
    private String keyId;              // public key to pass to frontend
    private String status;
    private String message;
}
