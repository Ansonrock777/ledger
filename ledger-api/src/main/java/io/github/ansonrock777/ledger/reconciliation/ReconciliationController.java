package io.github.ansonrock777.ledger.reconciliation;

import io.github.ansonrock777.ledger.reconciliation.ReconciliationService.RunSummary;
import io.github.ansonrock777.ledger.security.LedgerUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** STAFF only (SecurityConfig). */
@RestController
class ReconciliationController {

    record ReconcileRequest(@NotNull @Positive Long statementId) {}

    private final ReconciliationService service;

    ReconciliationController(ReconciliationService service) {
        this.service = service;
    }

    /** Safe to call again for the same statement: only what is still unmatched is looked at. */
    @PostMapping("/reconciliations")
    ResponseEntity<RunSummary> reconcile(
            @AuthenticationPrincipal LedgerUser me, @Valid @RequestBody ReconcileRequest request) {
        RunSummary run = service.reconcile(request.statementId(), me.id());
        return ResponseEntity.created(URI.create("/reconciliations/" + run.runId()))
                .body(run);
    }
}
