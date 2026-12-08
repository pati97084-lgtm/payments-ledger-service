package io.github.pati97084.ledger.journal;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.pati97084.ledger.common.ConflictException;
import io.github.pati97084.ledger.common.InsufficientFundsException;
import io.github.pati97084.ledger.common.NotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

    private static final String TRANSFER = """
            { "fromAccountId": 1, "toAccountId": 2, "amount": 25.00, "description": "Rent share" }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransactionService transactionService;

    private static TransactionResponse transaction() {
        return new TransactionResponse("6f1c2f0e-1111-4c7e-9d41-2b0d8d6f9a10", EntryType.TRANSFER, "USD",
                new BigDecimal("25.00"), "Rent share", false, null,
                List.of(new PostingResponse(1L, "AC0000000001", Direction.DEBIT, new BigDecimal("25.00"),
                                new BigDecimal("75.00")),
                        new PostingResponse(2L, "AC0000000002", Direction.CREDIT, new BigDecimal("25.00"),
                                new BigDecimal("25.00"))),
                Instant.parse("2027-02-01T10:00:00Z"));
    }

    @Test
    void newTransferIsCreatedAndPassesIdempotencyKey() throws Exception {
        when(transactionService.transfer(any(), eq("key-1"))).thenReturn(new PostedTransaction(transaction(), false));

        mockMvc.perform(post("/api/transactions/transfers")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSFER))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/transactions/6f1c2f0e-1111-4c7e-9d41-2b0d8d6f9a10")))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.type").value("TRANSFER"))
                .andExpect(jsonPath("$.postings.length()").value(2));

        verify(transactionService).transfer(
                eq(new TransferRequest(1L, 2L, new BigDecimal("25.00"), "Rent share")), eq("key-1"));
    }

    @Test
    void replayedTransferIsOkWithMarkerHeader() throws Exception {
        when(transactionService.transfer(any(), eq("key-1"))).thenReturn(new PostedTransaction(transaction(), true));

        mockMvc.perform(post("/api/transactions/transfers")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSFER))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"));
    }

    @Test
    void idempotencyKeyIsOptional() throws Exception {
        when(transactionService.transfer(any(), isNull())).thenReturn(new PostedTransaction(transaction(), false));

        mockMvc.perform(post("/api/transactions/transfers").contentType(MediaType.APPLICATION_JSON).content(TRANSFER))
                .andExpect(status().isCreated());
    }

    @Test
    void insufficientFundsExplainsTheShortfall() throws Exception {
        when(transactionService.transfer(any(), any())).thenThrow(
                new InsufficientFundsException("AC0000000001", new BigDecimal("10.00"), new BigDecimal("25.00")));

        mockMvc.perform(post("/api/transactions/transfers").contentType(MediaType.APPLICATION_JSON).content(TRANSFER))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Insufficient funds"))
                .andExpect(jsonPath("$.accountNumber").value("AC0000000001"))
                .andExpect(jsonPath("$.available").value(10.00))
                .andExpect(jsonPath("$.requested").value(25.00));
    }

    @Test
    void reusedKeyIsConflict() throws Exception {
        when(transactionService.transfer(any(), any()))
                .thenThrow(new ConflictException("Idempotency-Key key-1 was already used for a different request"));

        mockMvc.perform(post("/api/transactions/transfers")
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TRANSFER))
                .andExpect(status().isConflict());
    }

    @Test
    void amountMustBePositiveWithTwoDecimals() throws Exception {
        mockMvc.perform(post("/api/transactions/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                        { "fromAccountId": 1, "toAccountId": 2, "amount": 0 }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
        mockMvc.perform(post("/api/transactions/transfers").contentType(MediaType.APPLICATION_JSON).content("""
                        { "fromAccountId": 1, "toAccountId": 2, "amount": 1.234 }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void unknownTransactionIsNotFound() throws Exception {
        when(transactionService.get("missing")).thenThrow(new NotFoundException("Transaction", "missing"));

        mockMvc.perform(get("/api/transactions/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Transaction missing not found"));
    }

    @Test
    void reversalIsCreated() throws Exception {
        when(transactionService.reverse("abc")).thenReturn(transaction());

        mockMvc.perform(post("/api/transactions/abc/reversal"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"));
    }
}
