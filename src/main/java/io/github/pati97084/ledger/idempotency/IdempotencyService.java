package io.github.pati97084.ledger.idempotency;

import io.github.pati97084.ledger.common.BusinessRuleException;
import io.github.pati97084.ledger.common.ConflictException;
import io.github.pati97084.ledger.journal.JournalEntry;
import io.github.pati97084.ledger.journal.JournalEntryRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes money-moving requests safe to retry. The first request with a given key is
 * executed and its result remembered; repeats with the same key and payload get the
 * original entry back, and reusing a key for a different payload is rejected.
 * Two concurrent first requests with the same key are serialised by the unique
 * constraint on the key: one commits, the other rolls back entirely.
 */
@Service
public class IdempotencyService {

    static final int MAX_KEY_LENGTH = 80;

    /** Outcome of an idempotent operation. */
    public record Result(JournalEntry entry, boolean replayed) {
    }

    private final IdempotencyRepository records;
    private final JournalEntryRepository entries;
    private final Clock clock;

    public IdempotencyService(IdempotencyRepository records, JournalEntryRepository entries, Clock clock) {
        this.records = records;
        this.entries = entries;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Result execute(String key, String requestHash, Supplier<JournalEntry> operation) {
        if (key == null || key.isBlank()) {
            return new Result(operation.get(), false);
        }
        String normalizedKey = key.strip();
        if (normalizedKey.length() > MAX_KEY_LENGTH) {
            throw new BusinessRuleException("Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters");
        }

        Optional<IdempotencyRecord> existing = records.findByIdempotencyKey(normalizedKey);
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new ConflictException("Idempotency-Key " + normalizedKey
                        + " was already used for a different request");
            }
            JournalEntry original = entries.findByReference(existing.get().getEntryReference())
                    .orElseThrow(() -> new IllegalStateException("Entry for idempotency key " + normalizedKey
                            + " is missing"));
            return new Result(original, true);
        }

        JournalEntry entry = operation.get();
        records.save(new IdempotencyRecord(normalizedKey, requestHash, entry.getReference(), clock.instant()));
        return new Result(entry, false);
    }

    /**
     * SHA-256 of the request's significant fields. Amounts are normalised so that
     * {@code 10}, {@code 10.0} and {@code 10.00} count as the same request.
     */
    public static String hash(Object... parts) {
        String canonical = Arrays.stream(parts)
                .map(IdempotencyService::canonical)
                .collect(Collectors.joining("|"));
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static String canonical(Object part) {
        if (part == null) {
            return "";
        }
        if (part instanceof BigDecimal amount) {
            return amount.stripTrailingZeros().toPlainString();
        }
        return part.toString();
    }
}
