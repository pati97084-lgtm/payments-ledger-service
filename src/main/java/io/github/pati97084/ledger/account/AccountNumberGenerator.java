package io.github.pati97084.ledger.account;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/**
 * Issues random twelve character account numbers such as {@code AC4820193377}.
 */
@Component
public class AccountNumberGenerator {

    private static final int DIGITS = 10;
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final AccountRepository accounts;

    public AccountNumberGenerator(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public String next() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            StringBuilder number = new StringBuilder("AC");
            for (int i = 0; i < DIGITS; i++) {
                number.append(random.nextInt(10));
            }
            if (!accounts.existsByAccountNumber(number.toString())) {
                return number.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique account number");
    }
}
