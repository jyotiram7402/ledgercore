package com.ledgercore.wallet.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.wallet.integration.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

/**
 * End-to-end web-layer test with real JWT security enabled: authentication,
 * owner-derived wallet creation, and IDOR protection.
 */
@AutoConfigureMockMvc
class WalletControllerTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("creating a wallet requires authentication")
    void createRequiresAuth() throws Exception {
        mockMvc.perform(post("/api/v1/wallets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currency":"USD","type":"USER"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("an authenticated user creates and reads their own wallet")
    void createAndReadOwnWallet() throws Exception {
        String token = token("alice", "USER");

        String body = mockMvc.perform(post("/api/v1/wallets")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currency":"USD","type":"USER"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value("alice"))
                .andReturn().getResponse().getContentAsString();

        String walletId = objectMapper.readTree(body).get("id").asText();

        mockMvc.perform(get("/api/v1/wallets/{id}", walletId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value("alice"));
    }

    @Test
    @DisplayName("a user cannot read another user's wallet (IDOR blocked)")
    void cannotReadOthersWallet() throws Exception {
        String aliceToken = token("alice2", "USER");
        String bobToken = token("bob2", "USER");

        String body = mockMvc.perform(post("/api/v1/wallets")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currency":"USD"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String aliceWalletId = objectMapper.readTree(body).get("id").asText();

        mockMvc.perform(get("/api/v1/wallets/{id}", aliceWalletId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private String token(String username, String role) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TokenRequest(username, java.util.List.of(role)))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.get("token").asText();
    }
}
