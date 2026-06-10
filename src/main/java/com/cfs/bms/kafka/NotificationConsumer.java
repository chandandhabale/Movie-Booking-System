package com.cfs.bms.kafka;

import com.cfs.bms.event.BookingEvent;
import com.cfs.bms.event.PaymentEvent;
import com.cfs.bms.notification.EmailNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
public class NotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);
    private final EmailNotificationService emailService;

    public NotificationConsumer(EmailNotificationService emailService) {
        this.emailService = emailService;
    }

    @KafkaListener(topics = "${kafka.topic.booking-confirmed}", groupId = "${spring.kafka.consumer.group-id}")
    public void onBookingConfirmed(BookingEvent event,
                                   @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                   @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                                   @Header(KafkaHeaders.OFFSET) long offset) {
        log.info("Received BOOKING_CONFIRMED from topic={} partition={} offset={} booking={}",
                topic, partition, offset, event.getBookingNumber());
        try {
            emailService.sendBookingConfirmation(event);
        } catch (Exception e) {
            log.error("Failed to send booking confirmation email for {}: {}", event.getBookingNumber(), e.getMessage());
        }
    }

    @KafkaListener(topics = "${kafka.topic.booking-cancelled}", groupId = "${spring.kafka.consumer.group-id}")
    public void onBookingCancelled(BookingEvent event,
                                   @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        log.info("Received BOOKING_CANCELLED from topic={} booking={}", topic, event.getBookingNumber());
        try {
            emailService.sendBookingCancellation(event);
        } catch (Exception e) {
            log.error("Failed to send cancellation email for {}: {}", event.getBookingNumber(), e.getMessage());
        }
    }

    @KafkaListener(topics = "${kafka.topic.payment-success}", groupId = "${spring.kafka.consumer.group-id}")
    public void onPaymentSuccess(PaymentEvent event,
                                 @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        log.info("Received PAYMENT_SUCCESS from topic={} txn={}", topic, event.getTransactionId());
        try {
            emailService.sendPaymentSuccess(event);
        } catch (Exception e) {
            log.error("Failed to send payment success email for {}: {}", event.getTransactionId(), e.getMessage());
        }
    }

    @KafkaListener(topics = "${kafka.topic.payment-failed}", groupId = "${spring.kafka.consumer.group-id}")
    public void onPaymentFailed(PaymentEvent event,
                                @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        log.info("Received PAYMENT_FAILED from topic={} txn={}", topic, event.getTransactionId());
        try {
            emailService.sendPaymentFailure(event);
        } catch (Exception e) {
            log.error("Failed to send payment failure email for {}: {}", event.getTransactionId(), e.getMessage());
        }
    }
}
