package io.github.ansonrock777.ledger.security;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    record Me(long id, String username, String role) {}

    @GetMapping("/me")
    Me me(@AuthenticationPrincipal LedgerUser user) {
        return new Me(user.id(), user.getUsername(), user.role());
    }
}
