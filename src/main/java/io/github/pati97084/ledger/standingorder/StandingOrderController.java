package io.github.pati97084.ledger.standingorder;

import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Standing orders", description = "Recurring transfers between accounts")
public class StandingOrderController {

    private final StandingOrderService service;
    private final StandingOrderProcessor processor;
    private final Clock clock;

    public StandingOrderController(StandingOrderService service, StandingOrderProcessor processor, Clock clock) {
        this.service = service;
        this.processor = processor;
        this.clock = clock;
    }

    @PostMapping("/api/standing-orders")
    @Operation(summary = "Set up a recurring transfer")
    public ResponseEntity<StandingOrderResponse> create(@Valid @RequestBody CreateStandingOrderRequest request) {
        StandingOrderResponse order = service.create(request);
        return ResponseEntity.created(URI.create("/api/standing-orders/" + order.reference())).body(order);
    }

    @GetMapping("/api/standing-orders/{reference}")
    @Operation(summary = "Get a standing order")
    public StandingOrderResponse get(@PathVariable String reference) {
        return service.get(reference);
    }

    @GetMapping("/api/standing-orders/{reference}/runs")
    @Operation(summary = "Payment attempts, newest first")
    public PageResponse<StandingOrderRunResponse> runs(@PathVariable String reference,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return service.runs(reference, page, size);
    }

    @GetMapping("/api/accounts/{accountId}/standing-orders")
    @Operation(summary = "Standing orders paid from an account")
    public PageResponse<StandingOrderResponse> listForAccount(@PathVariable Long accountId,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "20") int size) {
        return service.listForAccount(accountId, page, size);
    }

    @PostMapping("/api/standing-orders/{reference}/pause")
    @Operation(summary = "Stop payments until resumed")
    public StandingOrderResponse pause(@PathVariable String reference) {
        return service.pause(reference);
    }

    @PostMapping("/api/standing-orders/{reference}/resume")
    @Operation(summary = "Resume a paused or suspended order; missed dates are skipped")
    public StandingOrderResponse resume(@PathVariable String reference) {
        return service.resume(reference);
    }

    @PostMapping("/api/standing-orders/{reference}/cancel")
    @Operation(summary = "Cancel for good")
    public StandingOrderResponse cancel(@PathVariable String reference) {
        return service.cancel(reference);
    }

    @PostMapping("/api/standing-orders/process")
    @Operation(summary = "Operations: pay everything due up to a date (today by default); "
            + "normally done by the daily job")
    public ProcessingSummary process(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        LocalDate processFor = date == null ? today : date;
        if (processFor.isAfter(today)) {
            throw new BusinessRuleException("Standing orders cannot be paid ahead of time");
        }
        return processor.processDue(processFor);
    }
}
