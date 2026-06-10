package com.cfs.bms.kafka;

import com.cfs.bms.event.BookingEvent;
import com.cfs.bms.event.PaymentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Component
public class BookingEventProducer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${kafka.topic.booking-confirmed}")
    private String bookingConfirmedTopic;

    @Value("${kafka.topic.booking-cancelled}")
    private String bookingCancelledTopic;

    @Value("${kafka.topic.payment-success}")
    private String paymentSuccessTopic;

    @Value("${kafka.topic.payment-failed}")
    private String paymentFailedTopic;

    public BookingEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishBookingConfirmed(BookingEvent event) {
        publishEvent(bookingConfirmedTopic, event.getBookingNumber(), event);
    }

    public void publishBookingCancelled(BookingEvent event) {
        publishEvent(bookingCancelledTopic, event.getBookingNumber(), event);
    }

    public void publishPaymentSuccess(PaymentEvent event) {
        publishEvent(paymentSuccessTopic, event.getTransactionId(), event);
    }

    public void publishPaymentFailed(PaymentEvent event) {
        publishEvent(paymentFailedTopic, event.getTransactionId(), event);
    }

    private void publishEvent(String topic, String key, Object event) {
        log.info("Publishing event to topic: {} with key: {}", topic, key);
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(topic, key, event);
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish event to topic: {} key: {} - {}", topic, key, ex.getMessage());
            } else {
                log.info("Event published to topic: {} partition: {} offset: {}",
                        topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }
}
