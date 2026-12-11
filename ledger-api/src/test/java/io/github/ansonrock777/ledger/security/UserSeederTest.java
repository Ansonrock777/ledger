package io.github.ansonrock777.ledger.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

@IntegrationTest
class UserSeederTest {

    @Autowired
    UserSeeder seeder;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder encoder;

    @Test
    void seedsDemoUsersWithBcryptHashesAndIsSafeToRunTwice() {
        // The only test that seeds: the first run creates all three users.
        assertThat(seeder.seed("user-secret", "staff-secret")).isEqualTo(3);
        int secondRun = seeder.seed("user-secret", "staff-secret");
        assertThat(secondRun).isZero();

        String ashaHash = jdbc.sql("SELECT password_hash FROM users WHERE username = 'asha'")
                .query(String.class)
                .single();
        assertThat(ashaHash).startsWith("$2").doesNotContain("user-secret");
        assertThat(encoder.matches("user-secret", ashaHash)).isTrue();

        String staffRole = jdbc.sql("SELECT role FROM users WHERE username = 'staff'")
                .query(String.class)
                .single();
        assertThat(staffRole).isEqualTo("STAFF");

        long ashaAccounts = jdbc.sql("""
                        SELECT count(*) FROM accounts a JOIN users u ON u.id = a.owner_user_id
                        WHERE u.username = 'asha' AND a.type = 'USER'
                        """).query(Long.class).single();
        assertThat(ashaAccounts).isEqualTo(1);
        assertThat(accountsOf("ravi")).isEqualTo(1);
        assertThat(accountsOf("staff")).as("staff gets no account").isZero();
    }

    private long accountsOf(String username) {
        return jdbc.sql("SELECT count(*) FROM accounts a JOIN users u ON u.id = a.owner_user_id WHERE u.username = :u")
                .param("u", username)
                .query(Long.class)
                .single();
    }
}
