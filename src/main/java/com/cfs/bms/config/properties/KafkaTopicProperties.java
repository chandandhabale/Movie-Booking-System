package com.cfs.bms.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "kafka.topic")
public class KafkaTopicProperties {
    private String bookingConfirmed = "booking-confirmed";
    private String bookingCancelled = "booking-cancelled";
    private String paymentSuccess = "payment-success";
    private String paymentFailed = "payment-failed";

    public String getBookingConfirmed() { return bookingConfirmed; }
    public void setBookingConfirmed(String bookingConfirmed) { this.bookingConfirmed = bookingConfirmed; }
    public String getBookingCancelled() { return bookingCancelled; }
    public void setBookingCancelled(String bookingCancelled) { this.bookingCancelled = bookingCancelled; }
    public String getPaymentSuccess() { return paymentSuccess; }
    public void setPaymentSuccess(String paymentSuccess) { this.paymentSuccess = paymentSuccess; }
    public String getPaymentFailed() { return paymentFailed; }
    public void setPaymentFailed(String paymentFailed) { this.paymentFailed = paymentFailed; }
}
