package com.ledgercore.ledger.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Consumer error handling: retry a failing record a few times with a fixed
 * backoff, then route it to the dead-letter topic ({@code <topic>.DLT}) via
 * {@link DeadLetterPublishingRecoverer}, which attaches the exception message,
 * stack trace and original topic/partition/offset as headers (error metadata).
 *
 * <p>Spring Boot wires a {@link org.springframework.kafka.listener.CommonErrorHandler}
 * bean into the auto-configured listener container factory automatically.
 */
@Configuration
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);
        // 3 retries, 2s apart, then publish to the DLT.
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(2000L, 3L));
        handler.setRetryListeners((ConsumerRecord<?, ?> record, Exception ex, int deliveryAttempt) ->
                log.warn("Retry {} for record at {}-{}@{}: {}",
                        deliveryAttempt, record.topic(), record.partition(), record.offset(),
                        ex.getMessage()));
        return handler;
    }
}
