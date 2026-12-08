package io.github.pati97084.ledger.standingorder;

import io.github.pati97084.ledger.account.Account;
import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.Money;
import io.github.pati97084.ledger.common.NotFoundException;
import io.github.pati97084.ledger.common.PageResponse;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Setting up and managing standing orders; payments are made by {@link StandingOrderProcessor}. */
@Service
@Transactional
public class StandingOrderService {

    static final int MAX_PAGE_SIZE = 100;
    private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int REFERENCE_LENGTH = 10;

    private final SecureRandom random = new SecureRandom();
    private final StandingOrderRepository orders;
    private final StandingOrderRunRepository runs;
    private final AccountRepository accounts;
    private final Clock clock;

    public StandingOrderService(StandingOrderRepository orders, StandingOrderRunRepository runs,
                                AccountRepository accounts, Clock clock) {
        this.orders = orders;
        this.runs = runs;
        this.accounts = accounts;
        this.clock = clock;
    }

    public StandingOrderResponse create(CreateStandingOrderRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new BusinessRuleException("Cannot set up a standing order to the same account");
        }
        Account from = customerAccount(request.fromAccountId());
        Account to = customerAccount(request.toAccountId());
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw new BusinessRuleException("Both accounts must use the same currency, but "
                    + from.getAccountNumber() + " is in " + from.getCurrency() + " and "
                    + to.getAccountNumber() + " is in " + to.getCurrency());
        }
        if (!from.canBeCredited() || !to.canBeCredited()) {
            throw new BusinessRuleException("Closed accounts cannot have standing orders");
        }
        BigDecimal amount = Money.positiveAmount(request.amount(), from.getCurrency());
        if (request.startOn().isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("startOn cannot be in the past");
        }

        StandingOrder order = new StandingOrder(newReference(), from, to, from.getCurrency(), amount,
                blankToNull(request.description()), request.frequency(), request.startOn(), request.endOn(),
                clock.instant());
        return StandingOrderResponse.from(orders.save(order));
    }

    @Transactional(readOnly = true)
    public StandingOrderResponse get(String reference) {
        return StandingOrderResponse.from(require(reference));
    }

    @Transactional(readOnly = true)
    public PageResponse<StandingOrderResponse> listForAccount(Long accountId, int page, int size) {
        if (!accounts.existsById(accountId)) {
            throw new NotFoundException("Account", accountId);
        }
        return PageResponse.from(orders.findBySourceAccountIdOrderByIdDesc(accountId, pageOf(page, size)),
                StandingOrderResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<StandingOrderRunResponse> runs(String reference, int page, int size) {
        StandingOrder order = require(reference);
        return PageResponse.from(runs.findByOrderIdOrderByRunOnDesc(order.getId(), pageOf(page, size)),
                StandingOrderRunResponse::from);
    }

    public StandingOrderResponse pause(String reference) {
        StandingOrder order = require(reference);
        order.pause(clock.instant());
        return StandingOrderResponse.from(order);
    }

    public StandingOrderResponse resume(String reference) {
        StandingOrder order = require(reference);
        Instant now = clock.instant();
        order.resume(LocalDate.now(clock), now);
        return StandingOrderResponse.from(order);
    }

    public StandingOrderResponse cancel(String reference) {
        StandingOrder order = require(reference);
        order.cancel(clock.instant());
        return StandingOrderResponse.from(order);
    }

    private StandingOrder require(String reference) {
        return orders.findByReference(reference)
                .orElseThrow(() -> new NotFoundException("Standing order", reference));
    }

    private Account customerAccount(Long accountId) {
        Account account = accounts.findById(accountId).orElseThrow(() -> new NotFoundException("Account", accountId));
        if (account.getType() == AccountType.SYSTEM) {
            throw new BusinessRuleException("System accounts cannot be used directly");
        }
        return account;
    }

    private String newReference() {
        StringBuilder reference = new StringBuilder("SO");
        for (int i = 0; i < REFERENCE_LENGTH; i++) {
            reference.append(REFERENCE_ALPHABET.charAt(random.nextInt(REFERENCE_ALPHABET.length())));
        }
        return reference.toString();
    }

    private static PageRequest pageOf(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
