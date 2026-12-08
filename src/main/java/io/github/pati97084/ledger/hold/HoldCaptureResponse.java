package io.github.pati97084.ledger.hold;

import io.github.pati97084.ledger.journal.TransactionResponse;

public record HoldCaptureResponse(HoldResponse hold, TransactionResponse transaction) {
}
