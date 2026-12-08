package io.github.pati97084.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Drives the HTTP API end to end with real commits, the way a client would.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LedgerApiFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void depositTransferHoldAndStatement() throws Exception {
        long wallet = openAccount("Ana Lopez", "CUSTOMER");
        long shop = openAccount("Corner Cafe", "MERCHANT");
        String depositKey = "deposit-" + UUID.randomUUID();
        Map<String, Object> deposit = Map.of("accountId", wallet, "amount", 150.00, "description", "Top-up");

        mockMvc.perform(json(post("/api/transactions/deposits"), deposit).header("Idempotency-Key", depositKey))
                .andExpect(status().isCreated());
        mockMvc.perform(json(post("/api/transactions/deposits"), deposit).header("Idempotency-Key", depositKey))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"));

        mockMvc.perform(json(post("/api/transactions/transfers"),
                        Map.of("fromAccountId", wallet, "toAccountId", shop, "amount", 12.50, "description", "Lunch")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.postings[0].balanceAfter").value(137.50));

        JsonNode hold = body(mockMvc.perform(json(post("/api/holds"),
                        Map.of("accountId", wallet, "amount", 100.00, "description", "Hotel deposit")))
                .andExpect(status().isCreated())
                .andReturn());

        mockMvc.perform(get("/api/accounts/" + wallet + "/balance"))
                .andExpect(jsonPath("$.balance").value(137.50))
                .andExpect(jsonPath("$.held").value(100.00))
                .andExpect(jsonPath("$.available").value(37.50));

        mockMvc.perform(json(post("/api/transactions/transfers"),
                        Map.of("fromAccountId", wallet, "toAccountId", shop, "amount", 40.00)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Insufficient funds"));

        mockMvc.perform(json(post("/api/holds/" + hold.get("reference").asText() + "/capture"),
                        Map.of("destinationAccountId", shop, "amount", 80.00)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hold.status").value("CAPTURED"))
                .andExpect(jsonPath("$.transaction.type").value("HOLD_CAPTURE"));

        String today = LocalDate.now(ZoneOffset.UTC).toString();
        JsonNode statement = body(mockMvc.perform(get("/api/accounts/" + wallet + "/statement")
                        .param("from", today).param("to", today))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(statement.get("reconciled").asBoolean()).isTrue();
        assertThat(statement.get("lines")).hasSize(3);
        assertThat(statement.get("closingBalance").decimalValue()).isEqualByComparingTo("57.50");
    }

    @Test
    void reversingAPaymentRefundsIt() throws Exception {
        long wallet = openAccount("Sam Carter", "CUSTOMER");
        long shop = openAccount("Book Nook", "MERCHANT");
        mockMvc.perform(json(post("/api/transactions/deposits"), Map.of("accountId", wallet, "amount", 30.00)))
                .andExpect(status().isCreated());
        JsonNode payment = body(mockMvc.perform(json(post("/api/transactions/transfers"),
                        Map.of("fromAccountId", wallet, "toAccountId", shop, "amount", 30.00)))
                .andReturn());
        String reference = payment.get("reference").asText();

        mockMvc.perform(post("/api/transactions/" + reference + "/reversal"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reversalOf").value(reference));
        mockMvc.perform(post("/api/transactions/" + reference + "/reversal"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/accounts/" + wallet + "/balance"))
                .andExpect(jsonPath("$.balance").value(30.00));
    }

    @Test
    void systemAccountsAreNotListed() throws Exception {
        mockMvc.perform(get("/api/accounts").param("size", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.type == 'SYSTEM')]").isEmpty());
    }

    @Test
    void healthAndApiDocsAreExposed() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/v3/api-docs")).andExpect(jsonPath("$.info.title").value("Payments Ledger API"));
    }

    private long openAccount(String owner, String type) throws Exception {
        MvcResult result = mockMvc.perform(json(post("/api/accounts"),
                        Map.of("ownerName", owner, "currency", "USD", "type", type)))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result).get("id").asLong();
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
