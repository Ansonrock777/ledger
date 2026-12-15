package io.github.ansonrock777.ledger.reconciliation;

import io.github.ansonrock777.ledger.audit.AuditLog;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.reconciliation.ReviewRepository.BookEntryView;
import io.github.ansonrock777.ledger.reconciliation.ReviewRepository.BreakView;
import io.github.ansonrock777.ledger.reconciliation.ReviewRepository.MatchView;
import io.github.ansonrock777.ledger.reconciliation.engine.BreakType;
import io.github.ansonrock777.ledger.reconciliation.engine.Settings;
import io.github.ansonrock777.ledger.security.LedgerUser;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The human side of reconciliation (BUILD-PROMPT 6.2): confirm or reject suggestions, read and
 * explain breaks. STAFF only (SecurityConfig). Every decision writes an audit row in the same
 * transaction.
 */
@RestController
class ReviewController {

    static final int MAX_LIST = 200;
    private static final Set<String> MATCH_STATUSES = Set.of("SUGGESTED", "CONFIRMED", "REJECTED");
    private static final Set<String> BREAK_STATUSES = Set.of("OPEN", "EXPLAINED");

    record BreakList(Map<String, Long> counts, List<BreakView> items) {}

    record BreakDetail(BreakView breakInfo, List<BookEntryView> candidateEntries) {}

    record ExplainRequest(
            @NotBlank @Size(max = 1000) @Pattern(regexp = "[^\\x00]*", message = "must not contain NUL characters")
            String note) {}

    private final ReviewRepository review;
    private final AuditLog audit;

    ReviewController(ReviewRepository review, AuditLog audit, MeterRegistry meters) {
        this.review = review;
        this.audit = audit;
        // breaks_open (BUILD-PROMPT 9.1): read from the database at every scrape, never cached.
        Gauge.builder("breaks_open", review, ReviewRepository::openBreaks)
                .description("Reconciliation breaks waiting for an explanation")
                .register(meters);
    }

    // ---------- matches ----------

    @GetMapping("/matches")
    List<MatchView> matches(@RequestParam(defaultValue = "SUGGESTED") String status) {
        if (!MATCH_STATUSES.contains(status)) {
            throw ApiProblem.badRequest("status must be one of " + MATCH_STATUSES);
        }
        return review.matches(status, MAX_LIST);
    }

    @GetMapping("/matches/{id}")
    MatchView match(@PathVariable long id) {
        return review.match(id).orElseThrow(() -> ApiProblem.notFound("Match %d does not exist.".formatted(id)));
    }

    @PostMapping("/matches/{id}/confirm")
    @Transactional
    MatchView confirm(@AuthenticationPrincipal LedgerUser me, @PathVariable long id) {
        return decide(me, id, "CONFIRMED");
    }

    /** The line and entry become free again (trigger) and are never paired by the engine again. */
    @PostMapping("/matches/{id}/reject")
    @Transactional
    MatchView reject(@AuthenticationPrincipal LedgerUser me, @PathVariable long id) {
        return decide(me, id, "REJECTED");
    }

    private MatchView decide(LedgerUser me, long id, String status) {
        if (review.decide(id, status, me.id()) == 0) {
            if (!review.matchExists(id)) {
                throw ApiProblem.notFound("Match %d does not exist.".formatted(id));
            }
            throw ApiProblem.conflict(
                    "Match %d is not a pending suggestion (already decided, or automatic).".formatted(id));
        }
        if (status.equals("CONFIRMED")) {
            review.closeBreaksSettledBy(id, me.id());
        }
        audit.record(me.id(), status.equals("CONFIRMED") ? "CONFIRM_MATCH" : "REJECT_MATCH", "match", id, Map.of());
        return review.match(id).orElseThrow();
    }

    // ---------- breaks ----------

    @GetMapping("/breaks")
    BreakList breaks(@RequestParam(required = false) String status, @RequestParam(required = false) String type) {
        if (status != null && !BREAK_STATUSES.contains(status)) {
            throw ApiProblem.badRequest("status must be one of " + BREAK_STATUSES);
        }
        if (type != null
                && java.util.Arrays.stream(BreakType.values())
                        .noneMatch(t -> t.name().equals(type))) {
            throw ApiProblem.badRequest("type must be one of " + List.of(BreakType.values()));
        }
        return new BreakList(review.breakCounts(), review.breaks(status, type, MAX_LIST));
    }

    @GetMapping("/breaks/{id}")
    BreakDetail breakDetail(@PathVariable long id) {
        BreakView b =
                review.breakView(id).orElseThrow(() -> ApiProblem.notFound("Break %d does not exist.".formatted(id)));
        List<BookEntryView> candidates = b.line() == null
                ? List.of()
                : review.candidateEntries(
                        b.line(),
                        Settings.DEFAULTS.dateWindowDays(),
                        b.type().equals(BreakType.AMBIGUOUS_GROUP.name()));
        return new BreakDetail(b, candidates);
    }

    @PostMapping("/breaks/{id}/explain")
    @Transactional
    BreakView explain(
            @AuthenticationPrincipal LedgerUser me, @PathVariable long id, @Valid @RequestBody ExplainRequest request) {
        String note = request.note().strip();
        if (note.isEmpty()) { // @NotBlank misses Unicode spaces such as U+2003
            throw ApiProblem.badRequest("note must not be blank.");
        }
        if (review.explain(id, note, me.id()) == 0) {
            if (!review.breakExists(id)) {
                throw ApiProblem.notFound("Break %d does not exist.".formatted(id));
            }
            throw ApiProblem.conflict("Break %d is already explained.".formatted(id));
        }
        audit.record(me.id(), "EXPLAIN_BREAK", "break", id, Map.of("note", note));
        return review.breakView(id).orElseThrow();
    }
}
