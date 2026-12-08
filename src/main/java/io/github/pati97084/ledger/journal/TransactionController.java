package io.github.pati97084.ledger.journal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/transactions")
@Tag(name = "Transactions", description = "Deposits, withdrawals, transfers and reversals")
public class TransactionController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping("/transfers")
    @Operation(summary = "Move money between two accounts")
    public ResponseEntity<TransactionResponse> transfer(
            @Parameter(description = "Client-generated key that makes retries safe")
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        return respond(transactionService.transfer(request, idempotencyKey));
    }

    @PostMapping("/deposits")
    @Operation(summary = "Credit an account with money from outside the ledger")
    public ResponseEntity<TransactionResponse> deposit(
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        return respond(transactionService.deposit(request, idempotencyKey));
    }

    @PostMapping("/withdrawals")
    @Operation(summary = "Pay money out of an account")
    public ResponseEntity<TransactionResponse> withdraw(
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody WithdrawalRequest request) {
        return respond(transactionService.withdraw(request, idempotencyKey));
    }

    @GetMapping("/{reference}")
    @Operation(summary = "Get a transaction with its postings")
    public TransactionResponse get(@PathVariable String reference) {
        return transactionService.get(reference);
    }

    @PostMapping("/{reference}/reversal")
    @Operation(summary = "Reverse a transaction")
    public ResponseEntity<TransactionResponse> reverse(@PathVariable String reference) {
        TransactionResponse reversal = transactionService.reverse(reference);
        return ResponseEntity.created(locationOf(reversal)).body(reversal);
    }

    /** New transactions are 201 Created; a replay of an earlier request is 200 with a marker header. */
    private static ResponseEntity<TransactionResponse> respond(PostedTransaction posted) {
        if (posted.replayed()) {
            return ResponseEntity.status(HttpStatus.OK)
                    .header(REPLAYED_HEADER, "true")
                    .body(posted.transaction());
        }
        return ResponseEntity.created(locationOf(posted.transaction())).body(posted.transaction());
    }

    private static URI locationOf(TransactionResponse transaction) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/transactions/{reference}")
                .buildAndExpand(transaction.reference())
                .toUri();
    }
}
