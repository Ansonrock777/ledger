package io.github.ansonrock777.ledger.reconciliation;

import io.github.ansonrock777.ledger.audit.AuditLog;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.reconciliation.ReconciliationRepository.DateRange;
import io.github.ansonrock777.ledger.reconciliation.engine.BankLine;
import io.github.ansonrock777.ledger.reconciliation.engine.BookEntry;
import io.github.ansonrock777.ledger.reconciliation.engine.Break;
import io.github.ansonrock777.ledger.reconciliation.engine.Match;
import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler;
import io.github.ansonrock777.ledger.reconciliation.engine.Reconciler.History;
import io.github.ansonrock777.ledger.reconciliation.engine.Result;
import io.github.ansonrock777.ledger.reconciliation.engine.Settings;
import java.time.Instant;
import java.time.LocalDate;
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
        repo.lockRuns();
        Instant startedAt = repo.now();
        if (!repo.statementExists(statementId)) {
            throw ApiProblem.notFound("Statement %d does not exist.".formatted(statementId));
        }
        DateRange dates = repo.statementDates(statementId)
                .orElseThrow(() -> new IllegalStateException("a stored statement always has lines"));
        List<BankLine> lines = repo.unmatchedLines(statementId);
        // Entries booked from lookaroundDays before the first bank date to as many after the last.
        LocalDate from = dates.from().minusDays(settings.lookaroundDays());
        LocalDate to = dates.to().plusDays(settings.lookaroundDays());
        List<BookEntry> entries = repo.unmatchedEntries(from, to);
        History history = new History(repo.rejectedPairs(statementId), repo.matchedLines(from, to));

        Result result = Reconciler.reconcile(lines, entries, settings, history);

        int suggested = (int) result.matches().stream().filter(Match::suggested).count();
        int matched = result.matches().size() - suggested;
        // Only breaks no earlier run raised are new (the run lock means no one adds any meanwhile).
        List<Break> newBreaks =
                result.breaks().stream().filter(b -> !repo.breakExists(b)).toList();
        long runId = repo.insertRun(statementId, staffUserId, startedAt, matched, suggested, newBreaks.size());
        for (Match m : result.matches()) {
            repo.insertMatch(runId, m);
            // Only a sure match settles old breaks; a suggestion does so when a human confirms it
            // (ReviewController), otherwise rejecting it would leave its line with no open break.
            if (!m.suggested()) {
                repo.closeBreaksSolvedBy(runId, staffUserId, m);
            }
        }
        for (Break b : newBreaks) {
            repo.insertBreak(runId, b);
        }
        RunSummary summary = new RunSummary(runId, statementId, matched, suggested, newBreaks.size());
        audit.record(staffUserId, "RECONCILE", "statement", statementId, summary);
        return summary;
    }
}
