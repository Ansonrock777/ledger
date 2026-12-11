package io.github.ansonrock777.ledger.account;

import io.github.ansonrock777.ledger.account.AccountRepository.Account;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.security.LedgerUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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

    /** STAFF reads any account; a USER only their own (the id in the URL is never trusted). */
    private static void requireReadable(LedgerUser me, Account account) {
        if (!me.isStaff() && !Long.valueOf(me.id()).equals(account.ownerUserId())) {
            throw ApiProblem.forbidden("Account %d is not yours.".formatted(account.id()));
        }
    }
}
