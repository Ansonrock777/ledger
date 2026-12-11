package io.github.ansonrock777.ledger.integrity;

import io.github.ansonrock777.ledger.integrity.BalanceIntegrityJob.Report;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /admin/integrity} (STAFF, by URL in SecurityConfig): run the check now. */
@RestController
class IntegrityController {

    private final BalanceIntegrityJob job;

    IntegrityController(BalanceIntegrityJob job) {
        this.job = job;
    }

    /** Always 200: the report itself says ok or not (the request worked; the ledger may not have). */
    @GetMapping("/admin/integrity")
    Report integrity() {
        return job.check();
    }

    /** Turns on @Scheduled (the daily run of the job). */
    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Scheduling {}
}
