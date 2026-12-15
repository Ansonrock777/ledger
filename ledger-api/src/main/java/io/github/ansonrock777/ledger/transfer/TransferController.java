package io.github.ansonrock777.ledger.transfer;

import io.github.ansonrock777.ledger.account.AccountRepository;
import io.github.ansonrock777.ledger.account.AccountRepository.Account;
import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.security.LedgerUser;
import io.github.ansonrock777.ledger.transfer.TransferService.PostResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TransferController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    /** Postgres text cannot hold NUL: refuse it here (400) instead of failing in the database (500). */
    private static final String NO_NUL = "[^\\x00]*";

    private static final String NO_NUL_MESSAGE = "must not contain NUL characters";

    record TransferRequest(
            @NotNull @Positive Long fromAccountId,
            @NotNull @Positive Long toAccountId,
            @NotNull @Positive Long amountPaise,

            @Size(max = 140) @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE)
            String memo) {}

    /** Deposit (money in from the bank) or withdrawal (money out to the bank). STAFF only. */
    record BankMoveRequest(
            @NotNull @Positive Long accountId,
            @NotNull @Positive Long amountPaise,

            @NotBlank
            @Size(max = 140)
            @Pattern(regexp = "[^\\x00-\\x1F\\x7F]*", message = "must not contain control characters")
            String bankReference,

            @Size(max = 140) @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE)
            String memo) {}

    private final TransferService transfers;
    private final AccountRepository accounts;

    TransferController(TransferService transfers, AccountRepository accounts) {
        this.transfers = transfers;
        this.accounts = accounts;
    }

    @PostMapping("/transfers")
    ResponseEntity<TransferView> transfer(
            @AuthenticationPrincipal LedgerUser me,
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        String key = checkedKey(idempotencyKey);
        Account from = accounts.find(request.fromAccountId())
                .orElseThrow(
                        () -> ApiProblem.notFound("Account %d does not exist.".formatted(request.fromAccountId())));
        if (from.ownerUserId() == null) {
            throw ApiProblem.unprocessable(
                    "Wrong account type", "A TRANSFER cannot move money out of the OUTSIDE account.");
        }
        // Only the owner moves money out of an account; STAFF too (they use deposits/withdrawals).
        if (from.ownerUserId() != me.id()) {
            throw ApiProblem.forbidden("Account %d is not yours.".formatted(from.id()));
        }
        PostResult result = transfers.post(new Posting(
                "TRANSFER",
                request.fromAccountId(),
                request.toAccountId(),
                request.amountPaise(),
                me.id(),
                key,
                null,
                request.memo(),
                null));
        return respond(result);
    }

    // STAFF only: enforced in SecurityConfig by URL. Money crosses the app's border through OUTSIDE.
    @PostMapping("/deposits")
    ResponseEntity<TransferView> deposit(
            @AuthenticationPrincipal LedgerUser me,
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody BankMoveRequest request) {
        return respond(transfers.post(new Posting(
                "DEPOSIT",
                accounts.outsideId(),
                request.accountId(),
                request.amountPaise(),
                me.id(),
                checkedKey(idempotencyKey),
                request.bankReference(),
                request.memo(),
                null)));
    }

    @PostMapping("/withdrawals")
    ResponseEntity<TransferView> withdraw(
            @AuthenticationPrincipal LedgerUser me,
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody BankMoveRequest request) {
        return respond(transfers.post(new Posting(
                "WITHDRAWAL",
                request.accountId(),
                accounts.outsideId(),
                request.amountPaise(),
                me.id(),
                checkedKey(idempotencyKey),
                request.bankReference(),
                request.memo(),
                null)));
    }

    // STAFF only: enforced in SecurityConfig by URL.
    @PostMapping("/transfers/{id}/reverse")
    ResponseEntity<TransferView> reverse(
            @AuthenticationPrincipal LedgerUser me,
            @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @PathVariable long id) {
        return respond(transfers.reverse(id, me.id(), checkedKey(idempotencyKey)));
    }

    static String checkedKey(String key) {
        if (key.isBlank() || key.length() > 255) {
            throw ApiProblem.badRequest("Idempotency-Key must be 1 to 255 characters.");
        }
        return key;
    }

    static ResponseEntity<TransferView> respond(PostResult result) {
        if (result.replayed()) {
            return ResponseEntity.status(HttpStatus.OK).header(REPLAYED, "true").body(result.transfer());
        }
        return ResponseEntity.created(
                        URI.create("/transfers/" + result.transfer().id()))
                .body(result.transfer());
    }
}
