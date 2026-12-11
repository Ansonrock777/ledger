package io.github.ansonrock777.ledger.reconciliation;

import io.github.ansonrock777.ledger.audit.AuditLog;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.reconciliation.ReconciliationRepository.DateRange;
import io.github.ansonrock777.ledger.reconciliation.engine.BankLine;
import io.github.ansonrock777.ledger.reconciliation.engine.BookEntry;
import io.github.ansonrock777.ledger.reconciliation.engine.Break;
import io.github.ansonrock777.ledger.reconciliation.engine.Match;
import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler;
import io.github.ansonrock777.ledger.reconciliation.engine.Result;
import io.github.ansonrock777.ledger.reconciliation.engine.Settings;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads what is still unmatched, asks the pure engine what to do, saves the answer. Safe to run
 * again: matched lines and entries are not loaded again, and a break already raised is not raised
 * twice (unique index + ON CONFLICT DO NOTHING).
 */
@Service
public class ReconciliationService {

    public record RunSummary(long runId, long statementId, int matched, int suggested, int breaks) {}

    private final ReconciliationRepository repo;
    private final AuditLog audit;
    private final Settings settings = Settings.DEFAULTS;

    ReconciliationService(ReconciliationRepository repo, AuditLog audit) {
        this.repo = repo;
        this.audit = audit;
    }

    @Transactional
    public RunSummary reconcile(long statementId, long staffUserId) {
        Instant startedAt = Instant.now();
        repo.lockRuns();
        if (!repo.statementExists(statementId)) {
            throw ApiProblem.notFound("Statement %d does not exist.".formatted(statementId));
        }
        DateRange dates = repo.statementDates(statementId)
                .orElseThrow(() -> new IllegalStateException("a stored statement always has lines"));
        List<BankLine> lines = repo.unmatchedLines(statementId);
        // Entries booked up to the date window before the first and after the last bank date.
        List<BookEntry> entries = repo.unmatchedEntries(
                dates.from().minusDays(settings.dateWindowDays()), dates.to().plusDays(settings.dateWindowDays()));

        Result result = Reconciler.reconcile(lines, entries, settings);

        int suggested = (int) result.matches().stream().filter(Match::suggested).count();
        int matched = result.matches().size() - suggested;
        long runId = repo.insertRun(
                statementId,
                staffUserId,
                startedAt,
                matched,
                suggested,
                result.breaks().size());
        for (Match m : result.matches()) {
            repo.insertMatch(runId, m);
        }
        for (Break b : result.breaks()) {
            repo.insertBreak(runId, b);
        }
        audit.record(
                staffUserId,
                "RECONCILE",
                "statement",
                statementId,
                new RunSummary(
                        runId, statementId, matched, suggested, result.breaks().size()));
        return new RunSummary(
                runId, statementId, matched, suggested, result.breaks().size());
    }
}
