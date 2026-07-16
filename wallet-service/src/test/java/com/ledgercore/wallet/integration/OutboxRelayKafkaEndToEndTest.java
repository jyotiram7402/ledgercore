package com.ledgercore.wallet.integration;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.event.EventType;
import com.ledgercore.common.event.KafkaTopics;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
import com.ledgercore.wallet.service.dto.TransferResult;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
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
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end proof of the transactional outbox → Kafka path against a <b>real</b>
 * Kafka broker (Testcontainers): a committed transfer is picked up by the relay
 * and published to the transactions topic, where an independent consumer reads
 * the {@code TransferCompleted} event. Requires Docker.
 */
@SpringBootTest
class OutboxRelayKafkaEndToEndTest {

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
        // Relay ON for this test, polling fast.
        registry.add("ledgercore.outbox.relay-enabled", () -> "true");
        registry.add("ledgercore.outbox.poll-interval-ms", () -> "200");
    }

    @Autowired
    private WalletService walletService;
    @Autowired
    private TransferService transferService;

    private KafkaConsumer<String, String> consumer;

    @AfterEach
    void closeConsumer() {
        if (consumer != null) {
            consumer.close();
        }
    }

    @Test
    @DisplayName("a committed transfer is relayed to Kafka and observed as TransferCompleted")
    void transferIsPublishedToKafka() {
        consumer = newConsumer();
        consumer.subscribe(List.of(KafkaTopics.TRANSACTIONS));

        Account from = walletService.createWallet("owner-" + UUID.randomUUID(), "USD", AccountType.USER);
        Account to = walletService.createWallet("owner-" + UUID.randomUUID(), "USD", AccountType.USER);
        transferService.deposit("dep-" + from.getId(), from.getId(), Money.ofMinor(5000, "USD"), "seed");
        TransferResult transfer = transferService.transfer("tr-" + UUID.randomUUID(),
                from.getId(), to.getId(), Money.ofMinor(2000, "USD"), "rent");

        AtomicReference<String> completedPayload = new AtomicReference<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                if (record.value().contains(EventType.TRANSFER_COMPLETED)
                        && record.value().contains(transfer.transactionId().toString())) {
                    completedPayload.set(record.value());
                }
            }
            assertThat(completedPayload.get())
                    .as("TransferCompleted event for tx %s on Kafka", transfer.transactionId())
                    .isNotNull();
        });

        // The message was keyed by an account id (per-account ordering).
        assertThat(completedPayload.get()).contains(from.getId().toString());
    }

    private KafkaConsumer<String, String> newConsumer() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "e2e-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        return new KafkaConsumer<>(props);
    }
}
