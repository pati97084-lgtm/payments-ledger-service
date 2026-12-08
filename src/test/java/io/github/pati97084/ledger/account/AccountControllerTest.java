package io.github.pati97084.ledger.account;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.hold.HoldService;
import io.github.pati97084.ledger.journal.StatementService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private StatementService statementService;

    @MockitoBean
    private HoldService holdService;

    @Test
    void openingAnAccountReturnsLocation() throws Exception {
        Instant now = Instant.parse("2027-02-01T10:00:00Z");
        when(accountService.open(any())).thenReturn(new AccountResponse(42L, "AC1234567890", "Ana Lopez", "USD",
                AccountType.CUSTOMER, AccountStatus.ACTIVE, new BigDecimal("0.00"), now, now));

        mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                        { "ownerName": "Ana Lopez", "currency": "USD", "type": "CUSTOMER" }
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/accounts/42")))
                .andExpect(jsonPath("$.accountNumber").value("AC1234567890"));
    }

    @Test
    void currencyMustBeThreeLetters() throws Exception {
        mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                        { "ownerName": "Ana Lopez", "currency": "US", "type": "CUSTOMER" }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currency").exists());
    }

    @Test
    void balanceShowsHeldAndAvailable() throws Exception {
        when(accountService.balance(42L)).thenReturn(new BalanceResponse(42L, "AC1234567890", "USD",
                new BigDecimal("100.00"), new BigDecimal("30.00"), new BigDecimal("70.00")));

        mockMvc.perform(get("/api/accounts/42/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.held").value(30.00))
                .andExpect(jsonPath("$.available").value(70.00));
    }

    @Test
    void statementNeedsDateRange() throws Exception {
        mockMvc.perform(get("/api/accounts/42/statement").param("from", "2027-01-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownAccountIsNotFound() throws Exception {
        when(accountService.get(7L)).thenThrow(new NotFoundException("Account", 7L));

        mockMvc.perform(get("/api/accounts/7"))
                .andExpect(status().isNotFound());
    }

    @Test
    void closingWithBalanceIsUnprocessable() throws Exception {
        when(accountService.close(42L)).thenThrow(
                new BusinessRuleException("Account AC1234567890 still has a balance of 12.00"));

        mockMvc.perform(post("/api/accounts/42/close"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Account AC1234567890 still has a balance of 12.00"));
    }
}
