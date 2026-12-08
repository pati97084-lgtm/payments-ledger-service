package io.github.pati97084.ledger.standingorder;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pati97084.ledger.account.AccountService;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.account.OpenAccountRequest;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "ledger.scheduling.enabled=false")
@AutoConfigureMockMvc
@Transactional
class StandingOrderApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AccountService accountService;

    private final LocalDate tomorrow = LocalDate.now(ZoneOffset.UTC).plusDays(1);

    @Test
    void standingOrderLifecycleOverHttp() throws Exception {
        long erin = open("Erin Api", "USD");
        long frank = open("Frank Api", "USD");

        JsonNode created = objectMapper.readTree(create(erin, frank, tomorrow, "25.00")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/standing-orders/SO")))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.nextRunOn").value(tomorrow.toString()))
                .andExpect(jsonPath("$.description").value("Pocket money"))
                .andReturn().getResponse().getContentAsString());
        String reference = created.get("reference").asText();

        mockMvc.perform(get("/api/standing-orders/{ref}", reference))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(25.00));
        mockMvc.perform(get("/api/accounts/{id}/standing-orders", erin))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].reference").value(reference));

        action(reference, "pause").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAUSED"));
        action(reference, "pause").andExpect(status().isUnprocessableEntity());
        action(reference, "resume").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        action(reference, "cancel").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        action(reference, "resume").andExpect(status().isUnprocessableEntity());

        mockMvc.perform(get("/api/standing-orders/{ref}/runs", reference))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void invalidOrdersAreRejected() throws Exception {
        long erin = open("Erin Api", "USD");
        long frank = open("Frank Api", "USD");
        long euro = open("Euro Api", "EUR");

        create(erin, erin, tomorrow, "10.00")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Cannot set up a standing order to the same account"));
        create(erin, frank, tomorrow.minusDays(2), "10.00")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("startOn cannot be in the past"));
        create(erin, euro, tomorrow, "10.00")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail", containsString("same currency")));
        create(erin, frank, tomorrow, "0")
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/standing-orders/{ref}", "SONOTHERE00")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/accounts/{id}/standing-orders", 987_654_321L)).andExpect(status().isNotFound());
    }

    @Test
    void ordersCannotBeProcessedAheadOfTime() throws Exception {
        mockMvc.perform(post("/api/standing-orders/process").param("date", tomorrow.toString()))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(post("/api/standing-orders/process"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedFor").value(tomorrow.minusDays(1).toString()));
    }

    private ResultActions create(long from, long to, LocalDate startOn, String amount) throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("fromAccountId", from);
        request.put("toAccountId", to);
        request.put("amount", amount);
        request.put("frequency", "WEEKLY");
        request.put("startOn", startOn.toString());
        request.put("description", "Pocket money");
        return mockMvc.perform(post("/api/standing-orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private ResultActions action(String reference, String action) throws Exception {
        return mockMvc.perform(post("/api/standing-orders/{ref}/" + action, reference));
    }

    private long open(String owner, String currency) {
        return accountService.open(new OpenAccountRequest(owner, currency, AccountType.CUSTOMER)).id();
    }
}
