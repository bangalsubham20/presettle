package io.github.fonaziero.presettle.rules;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Published inside the screening transaction after a payment is screened and
 * stored (see ADR 0011).
 * Synchronous listeners run in the same transaction, while the debtor account's
 * lock is held,
 * so they must stay short and make no external calls.
 * Transactional listeners registered for AFTER_COMMIT run after a successful
 * commit,
 * allowing metrics to count only committed screenings.
 */
public record ScreeningCompleted(
        UUID screeningId,
        String clientId,
        Payment payment,
        Decision decision,
        List<RuleHit> ruleHits,
        Instant screenedAt) {

    public ScreeningCompleted {
        ruleHits = List.copyOf(ruleHits);
    }
}