package io.github.ansonrock777.ledger.account;

import io.github.ansonrock777.ledger.account.AccountRepository.Account;
import io.github.ansonrock777.ledger.account.AccountRepository.EntryRow;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.security.LedgerUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
class AccountController {

    record CreateAccountRequest(@Positive Long ownerUserId) {}

    record AccountResponse(long id, Long ownerUserId, String type, long balancePaise, Instant createdAt) {

        static AccountResponse of(Account a) {
            return new AccountResponse(a.id(), a.ownerUserId(), a.type(), a.balance(), a.createdAt());
        }
    }

    record EntriesPage(long accountId, List<EntryRow> entries, Long nextAfterSeq) {}

    record BalanceAt(long accountId, Instant at, long balancePaise) {}

    static final int MAX_PAGE = 100;
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private final AccountRepository accounts;

    AccountController(AccountRepository accounts) {
        this.accounts = accounts;
    }

    /** A USER opens an account for themself (ownerUserId omitted or their own id); STAFF names the owner. */
    @PostMapping
    @Transactional
    ResponseEntity<AccountResponse> create(
            @AuthenticationPrincipal LedgerUser me, @Valid @RequestBody CreateAccountRequest request) {
        Long owner = request.ownerUserId() != null ? request.ownerUserId() : me.isStaff() ? null : me.id();
        if (owner == null) {
            throw ApiProblem.badRequest("STAFF must give ownerUserId.");
        }
        if (!me.isStaff() && owner != me.id()) {
            throw ApiProblem.forbidden("You can only open an account for yourself.");
        }
        if (!accounts.isCustomer(owner)) {
            throw ApiProblem.unprocessable("Unknown user", "User %d does not exist or is not a USER.".formatted(owner));
        }
        long id = accounts.create(owner);
        Account created = accounts.find(id)
                .orElseThrow(() -> new IllegalStateException("account %d not found right after insert".formatted(id)));
        return ResponseEntity.created(URI.create("/accounts/" + id)).body(AccountResponse.of(created));
    }

    @GetMapping("/{id}")
    AccountResponse get(@AuthenticationPrincipal LedgerUser me, @PathVariable long id) {
        Account account =
                accounts.find(id).orElseThrow(() -> ApiProblem.notFound("Account %d does not exist.".formatted(id)));
        requireReadable(me, account);
        return AccountResponse.of(account);
    }

    /** History, oldest first, one page at a time: pass the last seq you saw as afterSeq. */
    @GetMapping("/{id}/entries")
    EntriesPage entries(
            @AuthenticationPrincipal LedgerUser me,
            @PathVariable long id,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "50") int limit) {
        requireReadable(me, existing(id));
        if (afterSeq < 0 || limit < 1) {
            throw ApiProblem.badRequest("afterSeq must be 0 or more and limit at least 1.");
        }
        int pageSize = Math.min(limit, MAX_PAGE); // capped: one request can never ask for the whole table
        // Ask for one extra row: if it comes back, there is a next page.
        List<EntryRow> rows = accounts.entries(id, afterSeq, pageSize + 1);
        boolean more = rows.size() > pageSize;
        List<EntryRow> page = more ? rows.subList(0, pageSize) : rows;
        return new EntriesPage(id, page, more ? page.getLast().seq() : null);
    }

    /**
     * Balance as of {@code at}: an ISO-8601 instant ("2026-12-11T10:00:00Z", offsets allowed) or a
     * date ("2026-12-11"), meaning the END of that day in Asia/Kolkata (BUILD-PROMPT 6.2).
     */
    @GetMapping("/{id}/balance")
    BalanceAt balance(@AuthenticationPrincipal LedgerUser me, @PathVariable long id, @RequestParam String at) {
        requireReadable(me, existing(id));
        Instant instant = parseAt(at);
        return new BalanceAt(id, instant, accounts.balanceAt(id, instant));
    }

    /**
     * A date means "up to and including the last moment of that day in Kolkata": the start of the
     * next day minus one microsecond (Postgres keeps microseconds, so nothing fits in between).
     */
    static Instant parseAt(String at) {
        try {
            if (at.length() == 10) {
                return LocalDate.parse(at)
                        .plusDays(1)
                        .atStartOfDay(BUSINESS_ZONE)
                        .toInstant()
                        .minus(1, ChronoUnit.MICROS);
            }
            Instant instant = Instant.parse(at);
            // Java accepts years Postgres cannot store (+300000-01-01T00:00:00Z): that is bad input, not a 500.
            int year = instant.atOffset(ZoneOffset.UTC).getYear();
            if (year < 1 || year > 9999) {
                throw new DateTimeParseException("year out of range", at, 0);
            }
            return instant;
        } catch (DateTimeParseException e) {
            throw ApiProblem.badRequest(
                    "at must be an ISO-8601 instant like 2026-12-11T10:00:00Z or a date like 2026-12-11.");
        }
    }

    private Account existing(long id) {
        return accounts.find(id).orElseThrow(() -> ApiProblem.notFound("Account %d does not exist.".formatted(id)));
    }

    /** STAFF reads any account; a USER only their own (the id in the URL is never trusted). */
    private static void requireReadable(LedgerUser me, Account account) {
        if (!me.isStaff() && !Long.valueOf(me.id()).equals(account.ownerUserId())) {
            throw ApiProblem.forbidden("Account %d is not yours.".formatted(account.id()));
        }
    }
}
