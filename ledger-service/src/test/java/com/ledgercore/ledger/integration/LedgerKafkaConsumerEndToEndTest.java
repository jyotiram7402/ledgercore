package com.ledgercore.ledger.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.event.EventEnvelope;
import com.ledgercore.common.event.EventType;
import com.ledgercore.common.event.KafkaTopics;
import com.ledgercore.common.event.TransferCompletedEvent;
import com.ledgercore.ledger.repository.LedgerEntryRepository;
import com.ledgercore.ledger.service.ReconciliationService;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.Instant;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end proof of the Kafka → ledger-service projection path against a
 * <b>real</b> broker and the real {@code @KafkaListener}: an event produced to
 * the transactions topic is consumed and materialised as balanced double-entry.
 * Requires Docker.
 */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
class LedgerKafkaConsumerEndToEndTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    static {
        POSTGRES.start();
        KAFKA.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;
    @Autowired
    private ReconciliationService reconciliationService;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("an event on the topic is consumed and projected into balanced ledger entries")
    void eventIsProjectedIntoLedger() throws Exception {
        UUID txId = UUID.randomUUID();
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();

        TransferCompletedEvent event = new TransferCompletedEvent(
                txId, "TRANSFER", from, to, 4200, "USD", Instant.now());
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), EventType.TRANSFER_COMPLETED,
                "Transaction", from.toString(), Instant.now(), objectMapper.writeValueAsString(event));
        String payload = objectMapper.writeValueAsString(envelope);

        try (KafkaProducer<String, String> producer = newProducer()) {
            producer.send(new ProducerRecord<>(KafkaTopics.TRANSACTIONS, from.toString(), payload)).get();
            producer.flush();
        }

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(ledgerEntryRepository.findByTransactionIdOrderByCreatedAt(txId)).hasSize(2));

        assertThat(reconciliationService.reconcile().balanced()).isTrue();
    }

    private KafkaProducer<String, String> newProducer() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        return new KafkaProducer<>(props);
    }
}
