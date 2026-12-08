package io.github.pati97084.ledger.hold;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/holds")
@Tag(name = "Holds", description = "Authorise now, capture or release later")
public class HoldController {

    private final HoldService holdService;

    public HoldController(HoldService holdService) {
        this.holdService = holdService;
    }

    @PostMapping
    @Operation(summary = "Reserve funds on an account")
    public ResponseEntity<HoldResponse> place(@Valid @RequestBody PlaceHoldRequest request) {
        HoldResponse hold = holdService.place(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{reference}")
                .buildAndExpand(hold.reference())
                .toUri();
        return ResponseEntity.created(location).body(hold);
    }

    @GetMapping("/{reference}")
    @Operation(summary = "Get a hold")
    public HoldResponse get(@PathVariable String reference) {
        return holdService.get(reference);
    }

    @PostMapping("/{reference}/capture")
    @Operation(summary = "Capture all or part of a hold into another account")
    public HoldCaptureResponse capture(@PathVariable String reference,
                                       @Valid @RequestBody CaptureHoldRequest request) {
        return holdService.capture(reference, request);
    }

    @PostMapping("/{reference}/release")
    @Operation(summary = "Release a hold without capturing it")
    public HoldResponse release(@PathVariable String reference) {
        return holdService.release(reference);
    }
}
