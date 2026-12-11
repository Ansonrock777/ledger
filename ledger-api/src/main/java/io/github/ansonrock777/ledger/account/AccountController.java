package io.github.ansonrock777.ledger.account;

import io.github.ansonrock777.ledger.account.AccountRepository.Account;
import io.github.ansonrock777.ledger.common.ApiProblem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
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

    record CreateAccountRequest(@NotNull @Positive Long ownerUserId) {}

    record AccountResponse(long id, Long ownerUserId, String type, long balancePaise, Instant createdAt) {

        static AccountResponse of(Account a) {
            return new AccountResponse(a.id(), a.ownerUserId(), a.type(), a.balance(), a.createdAt());
        }
    }

    private final AccountRepository accounts;

    AccountController(AccountRepository accounts) {
        this.accounts = accounts;
    }

    // Until M4.1 (login) the owner comes from the body; after it, from the logged-in user.
    @PostMapping
    @Transactional
    ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        if (!accounts.userExists(request.ownerUserId())) {
            throw ApiProblem.unprocessable("Unknown user", "User %d does not exist.".formatted(request.ownerUserId()));
        }
        long id = accounts.create(request.ownerUserId());
        Account created = accounts.find(id)
                .orElseThrow(() -> new IllegalStateException("account %d not found right after insert".formatted(id)));
        return ResponseEntity.created(URI.create("/accounts/" + id)).body(AccountResponse.of(created));
    }

    @GetMapping("/{id}")
    AccountResponse get(@PathVariable long id) {
        return accounts.find(id)
                .map(AccountResponse::of)
                .orElseThrow(() -> ApiProblem.notFound("Account %d does not exist.".formatted(id)));
    }
}
