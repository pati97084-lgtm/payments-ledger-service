package io.github.pati97084.ledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PaymentsLedgerApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentsLedgerApplication.class, args);
    }
}
