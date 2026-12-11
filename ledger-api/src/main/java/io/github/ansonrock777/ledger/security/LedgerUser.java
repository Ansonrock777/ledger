package io.github.ansonrock777.ledger.security;

import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/**
 * The logged-in user. Carries the database id, so ownership checks compare ids and never trust an
 * id sent by the client (BOLA/IDOR, BUILD-PROMPT 6.4).
 */
public final class LedgerUser extends User {

    private final long id;
    private final String role;

    public LedgerUser(long id, String username, String passwordHash, String role) {
        super(username, passwordHash, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        this.id = id;
        this.role = role;
    }

    public long id() {
        return id;
    }

    /** USER or STAFF. */
    public String role() {
        return role;
    }

    public boolean isStaff() {
        return role.equals("STAFF");
    }
}
