package io.github.pati97084.ledger.hold;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pati97084.ledger.account.AccountService;
import io.github.pati97084.ledger.account.AccountType;
import io.github.pati97084.ledger.account.BalanceResponse;
import io.github.pati97084.ledger.account.OpenAccountRequest;
import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.InsufficientFundsException;
import io.github.pati97084.ledger.journal.DepositRequest;
import io.github.pati97084.ledger.journal.EntryType;
import io.github.pati97084.ledger.journal.TransactionService;
import io.github.pati97084.ledger.journal.TransferRequest;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class HoldServiceIntegrationTest {

    @Autowired
    private HoldService holdService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private TransactionService transactions;

    private long customer;
    private long merchant;

    @BeforeEach
    void setUp() {
        customer = accountService.open(new OpenAccountRequest("Ana Lopez", "USD", AccountType.CUSTOMER)).id();
        merchant = accountService.open(new OpenAccountRequest("Corner Cafe", "USD", AccountType.MERCHANT)).id();
        transactions.deposit(new DepositRequest(customer, new BigDecimal("100.00"), null), null);
    }

    private HoldResponse placeHold(String amount) {
        return holdService.place(new PlaceHoldRequest(customer, new BigDecimal(amount), "Fuel pre-auth", null));
    }

    @Test
    void holdReducesAvailableButNotLedgerBalance() {
        placeHold("70.00");

        BalanceResponse balance = accountService.balance(customer);

        assertThat(balance.balance()).isEqualByComparingTo("100.00");
        assertThat(balance.held()).isEqualByComparingTo("70.00");
        assertThat(balance.available()).isEqualByComparingTo("30.00");
    }

    @Test
    void heldFundsCannotBeSpentElsewhere() {
        placeHold("70.00");

        assertThatThrownBy(() -> transactions.transfer(
                new TransferRequest(customer, merchant, new BigDecimal("40.00"), null), null))
                .isInstanceOf(InsufficientFundsException.class);
        assertThatThrownBy(() -> placeHold("30.01")).isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void partialCaptureMovesCapturedAmountAndFreesTheRest() {
        HoldResponse hold = placeHold("70.00");

        HoldCaptureResponse capture = holdService.capture(hold.reference(),
                new CaptureHoldRequest(merchant, new BigDecimal("52.30")));

        assertThat(capture.hold().status()).isEqualTo(HoldStatus.CAPTURED);
        assertThat(capture.hold().captureTransaction()).isEqualTo(capture.transaction().reference());
        assertThat(capture.transaction().type()).isEqualTo(EntryType.HOLD_CAPTURE);
        assertThat(accountService.balance(customer).available()).isEqualByComparingTo("47.70");
        assertThat(accountService.balance(merchant).balance()).isEqualByComparingTo("52.30");
    }

    @Test
    void fullCaptureOfEverythingAvailableSucceeds() {
        HoldResponse hold = placeHold("100.00");

        holdService.capture(hold.reference(), new CaptureHoldRequest(merchant, null));

        assertThat(accountService.balance(customer).balance()).isEqualByComparingTo("0.00");
    }

    @Test
    void releasingFreesFundsAndBlocksLaterCapture() {
        HoldResponse hold = placeHold("70.00");

        holdService.release(hold.reference());

        assertThat(accountService.balance(customer).available()).isEqualByComparingTo("100.00");
        assertThatThrownBy(() -> holdService.capture(hold.reference(), new CaptureHoldRequest(merchant, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void expiredHoldsAreReleasedByTheJob() {
        HoldResponse hold = holdService.place(new PlaceHoldRequest(customer, new BigDecimal("10.00"), null, 5));

        int expired = holdService.expireDue(Instant.now().plus(Duration.ofMinutes(6)));

        assertThat(expired).isGreaterThanOrEqualTo(1);
        assertThat(holdService.get(hold.reference()).status()).isEqualTo(HoldStatus.EXPIRED);
        assertThat(accountService.balance(customer).held()).isEqualByComparingTo("0");
    }

    @Test
    void accountWithActiveHoldsCannotClose() {
        placeHold("5.00");

        assertThatThrownBy(() -> accountService.close(customer))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("active holds");
    }
}
