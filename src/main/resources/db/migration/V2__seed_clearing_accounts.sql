-- One system account per supported currency. Money entering or leaving the ledger
-- (deposits and withdrawals) is booked against these so every entry stays balanced.
INSERT INTO accounts (account_number, owner_name, currency, account_type, status, balance,
                      allow_negative, created_at, updated_at, version)
VALUES ('SYS-USD-CLEARING', 'External clearing (USD)', 'USD', 'SYSTEM', 'ACTIVE', 0.00, TRUE,
        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
       ('SYS-EUR-CLEARING', 'External clearing (EUR)', 'EUR', 'SYSTEM', 'ACTIVE', 0.00, TRUE,
        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
       ('SYS-GBP-CLEARING', 'External clearing (GBP)', 'GBP', 'SYSTEM', 'ACTIVE', 0.00, TRUE,
        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
