package io.github.ansonrock777.ledger.security;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the demo users (asha and ravi as USER, staff as STAFF) and one account for each USER.
 * There is no sign-up screen (BUILD-PROMPT 3.3). Safe to run on every start: existing users are
 * left alone. Passwords come from the environment and are stored only as BCrypt hashes.
 */
@Component
public class UserSeeder {

    record SeedUser(String username, String role) {}

    static final List<SeedUser> USERS =
            List.of(new SeedUser("asha", "USER"), new SeedUser("ravi", "USER"), new SeedUser("staff", "STAFF"));

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;

    public UserSeeder(JdbcClient jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    /** Returns how many users were newly created. */
    @Transactional
    public int seed(String userPassword, String staffPassword) {
        int created = 0;
        for (SeedUser user : USERS) {
            String password = user.role().equals("STAFF") ? staffPassword : userPassword;
            Optional<Long> newId = jdbc.sql("""
                            INSERT INTO users (username, password_hash, role)
                            VALUES (:username, :hash, :role)
                            ON CONFLICT (username) DO NOTHING
                            RETURNING id
                            """)
                    .param("username", user.username())
                    .param("hash", passwordEncoder.encode(password))
                    .param("role", user.role())
                    .query(Long.class)
                    .optional();
            if (newId.isPresent()) {
                created++;
                if (user.role().equals("USER")) {
                    jdbc.sql("INSERT INTO accounts (owner_user_id, type) VALUES (:owner, 'USER')")
                            .param("owner", newId.get())
                            .update();
                }
            }
        }
        return created;
    }
}
