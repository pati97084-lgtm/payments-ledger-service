package io.github.pati97084.ledger.standingorder;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pati97084.ledger.account.AccountRepository;
import io.github.pati97084.ledger.account.AccountService;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.account.OpenAccountRequest;
import io.github.pati97084.ledger.journal.DepositRequest;
import io.github.pati97084.ledger.journal.TransactionService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Processing runs each payment in its own transaction, so these tests commit for real
 * instead of rolling back. Every test opens its own accounts and leaves its orders in a
 * state where later runs will not pick them up.
 */
@SpringBootTest(properties = "ledger.scheduling.enabled=false")
class StandingOrderProcessingTest {

    @Autowired
    private AccountService accountService;
    @Autowired
    private TransactionService transactions;
    @Autowired
    private AccountRepository accounts;
    @Autowired
    private StandingOrderService service;
    @Autowired
    private StandingOrderProcessor processor;

    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    @Test
    void monthlyOrderPaysEachDateOnceAndCompletesAfterItsEndDate() {
        long alice = open("Alice Standing");
        long bob = open("Bob Standing");
        deposit(alice, "1000.00");
        LocalDate start = today.plusDays(1);
        LocalDate end = start.plusMonths(2);

        StandingOrderResponse order = service.create(new CreateStandingOrderRequest(alice, bob,
                new BigDecimal("100"), StandingOrderFrequency.MONTHLY, start, end, "Rent share"));
        assertThat(order.status()).isEqualTo(StandingOrderStatus.ACTIVE);
        assertThat(order.nextRunOn()).isEqualTo(start);

        processor.processDue(today);
        assertThat(balanceOf(alice)).isEqualByComparingTo("1000.00");

        processor.processDue(start);
        processor.processDue(start);
        assertThat(balanceOf(alice)).isEqualByComparingTo("900.00");
        assertThat(balanceOf(bob)).isEqualByComparingTo("100.00");
        assertThat(service.get(order.reference()).nextRunOn())
                .isEqualTo(ScheduleCalculator.next(start, StandingOrderFrequency.MONTHLY, start.getDayOfMonth()));

        // Processing was "down" for two months: both outstanding dates are paid.
        processor.processDue(end.plusDays(3));

        assertThat(balanceOf(alice)).isEqualByComparingTo("700.00");
        assertThat(balanceOf(bob)).isEqualByComparingTo("300.00");
        StandingOrderResponse finished = service.get(order.reference());
        assertThat(finished.status()).isEqualTo(StandingOrderStatus.COMPLETED);
        assertThat(finished.nextRunOn()).isNull();

        List<StandingOrderRunResponse> history = service.runs(order.reference(), 0, 10).content();
        assertThat(history).hasSize(3).allMatch(run -> run.outcome() == RunOutcome.SUCCEEDED);
        assertThat(history).extracting(StandingOrderRunResponse::transactionReference).doesNotHaveDuplicates();
        assertThat(history.get(0).runOn()).isEqualTo(end);
    }

    @Test
    void failedPaymentsAreSkippedAndRepeatedFailuresSuspendTheOrder() {
        long carol = open("Carol Standing");
        long dan = open("Dan Standing");
        deposit(carol, "50.00");
        LocalDate start = today.plusDays(1);
        StandingOrderResponse order = service.create(new CreateStandingOrderRequest(carol, dan,
                new BigDecimal("80.00"), StandingOrderFrequency.WEEKLY, start, null, null));

        ProcessingSummary first = processor.processDue(start);

        assertThat(first.failed()).isGreaterThanOrEqualTo(1);
        assertThat(balanceOf(carol)).isEqualByComparingTo("50.00");
        StandingOrderResponse afterFailure = service.get(order.reference());
        assertThat(afterFailure.status()).isEqualTo(StandingOrderStatus.ACTIVE);
        assertThat(afterFailure.consecutiveFailures()).isEqualTo(1);
        assertThat(afterFailure.lastError()).contains("available");
        assertThat(afterFailure.nextRunOn()).isEqualTo(start.plusWeeks(1));

        deposit(carol, "100.00");
        processor.processDue(start.plusWeeks(1));
        assertThat(balanceOf(carol)).isEqualByComparingTo("70.00");
        assertThat(balanceOf(dan)).isEqualByComparingTo("80.00");
        assertThat(service.get(order.reference()).consecutiveFailures()).isZero();

        processor.processDue(start.plusWeeks(4));

        StandingOrderResponse suspended = service.get(order.reference());
        assertThat(suspended.status()).isEqualTo(StandingOrderStatus.SUSPENDED);
        assertThat(suspended.consecutiveFailures()).isEqualTo(3);
        assertThat(suspended.nextRunOn()).isEqualTo(start.plusWeeks(5));
        assertThat(balanceOf(carol)).isEqualByComparingTo("70.00");

        StandingOrderResponse resumed = service.resume(order.reference());
        assertThat(resumed.status()).isEqualTo(StandingOrderStatus.ACTIVE);
        assertThat(resumed.nextRunOn()).isEqualTo(start.plusWeeks(5));
        assertThat(service.cancel(order.reference()).status()).isEqualTo(StandingOrderStatus.CANCELLED);

        List<StandingOrderRunResponse> history = service.runs(order.reference(), 0, 10).content();
        assertThat(history).extracting(StandingOrderRunResponse::outcome).containsExactly(
                RunOutcome.FAILED, RunOutcome.FAILED, RunOutcome.FAILED, RunOutcome.SUCCEEDED, RunOutcome.FAILED);
    }

    private long open(String owner) {
        return accountService.open(new OpenAccountRequest(owner, "USD", AccountType.CUSTOMER)).id();
    }

    private void deposit(long accountId, String amount) {
        transactions.deposit(new DepositRequest(accountId, new BigDecimal(amount), null), null);
    }

    private BigDecimal balanceOf(long accountId) {
        return accounts.findById(accountId).orElseThrow().getBalance();
    }
}
