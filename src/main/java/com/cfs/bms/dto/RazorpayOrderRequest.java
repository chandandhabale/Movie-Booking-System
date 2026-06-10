package com.cfs.bms.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RazorpayOrderRequest {
    private Long userId;
    private Long showId;
    private List<Long> seatIds;
    private String paymentMethod; // CARD, UPI, NET_BANKING etc.
}
