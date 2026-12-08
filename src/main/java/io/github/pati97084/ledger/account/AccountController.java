package io.github.pati97084.ledger.account;

import io.github.pati97084.ledger.common.PageResponse;
import io.github.pati97084.ledger.hold.HoldResponse;
import io.github.pati97084.ledger.hold.HoldService;
import io.github.pati97084.ledger.journal.StatementLine;
import io.github.pati97084.ledger.journal.StatementResponse;
import io.github.pati97084.ledger.journal.StatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Accounts", description = "Opening accounts, balances, statements and account status")
public class AccountController {

    private final AccountService accountService;
    private final StatementService statementService;
    private final HoldService holdService;

    public AccountController(AccountService accountService, StatementService statementService,
                             HoldService holdService) {
        this.accountService = accountService;
        this.statementService = statementService;
        this.holdService = holdService;
    }

    @PostMapping
    @Operation(summary = "Open a customer or merchant account")
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        AccountResponse account = accountService.open(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(account.id())
                .toUri();
        return ResponseEntity.created(location).body(account);
    }

    @GetMapping
    @Operation(summary = "List accounts, optionally filtered by owner name")
    public PageResponse<AccountResponse> list(@RequestParam(required = false) String ownerName,
                                              @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return accountService.list(ownerName, pageable);
    }

    @GetMapping("/{accountId}")
    @Operation(summary = "Get an account")
    public AccountResponse get(@PathVariable Long accountId) {
        return accountService.get(accountId);
    }

    @GetMapping("/{accountId}/balance")
    @Operation(summary = "Ledger, held and available balance")
    public BalanceResponse balance(@PathVariable Long accountId) {
        return accountService.balance(accountId);
    }

    @GetMapping("/{accountId}/statement")
    @Operation(summary = "Statement for a date range (UTC, inclusive)")
    public StatementResponse statement(
            @PathVariable Long accountId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return statementService.statement(accountId, from, to);
    }

    @GetMapping("/{accountId}/history")
    @Operation(summary = "Postings on the account, newest first")
    public PageResponse<StatementLine> history(@PathVariable Long accountId,
                                               @PageableDefault(size = 50) Pageable pageable) {
        return statementService.history(accountId, pageable);
    }

    @GetMapping("/{accountId}/holds")
    @Operation(summary = "Authorisation holds on the account, newest first")
    public PageResponse<HoldResponse> holds(@PathVariable Long accountId,
                                            @PageableDefault(size = 20) Pageable pageable) {
        return holdService.listForAccount(accountId, pageable);
    }

    @PostMapping("/{accountId}/freeze")
    @Operation(summary = "Block outgoing payments")
    public AccountResponse freeze(@PathVariable Long accountId) {
        return accountService.freeze(accountId);
    }

    @PostMapping("/{accountId}/unfreeze")
    @Operation(summary = "Allow outgoing payments again")
    public AccountResponse unfreeze(@PathVariable Long accountId) {
        return accountService.unfreeze(accountId);
    }

    @PostMapping("/{accountId}/close")
    @Operation(summary = "Close an account with a zero balance")
    public AccountResponse close(@PathVariable Long accountId) {
        return accountService.close(accountId);
    }
}
