package com.cfs.bms.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    @Value("${kafka.topic.booking-confirmed}")
    private String bookingConfirmedTopic;

    @Value("${kafka.topic.booking-cancelled}")
    private String bookingCancelledTopic;

    @Value("${kafka.topic.payment-success}")
    private String paymentSuccessTopic;

    @Value("${kafka.topic.payment-failed}")
    private String paymentFailedTopic;

    @Bean
    NewTopic bookingConfirmedTopic() {
        return TopicBuilder.name(bookingConfirmedTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    NewTopic bookingCancelledTopic() {
        return TopicBuilder.name(bookingCancelledTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    NewTopic paymentSuccessTopic() {
        return TopicBuilder.name(paymentSuccessTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    NewTopic paymentFailedTopic() {
        return TopicBuilder.name(paymentFailedTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
