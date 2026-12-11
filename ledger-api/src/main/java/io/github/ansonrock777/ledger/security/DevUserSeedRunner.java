package io.github.ansonrock777.ledger.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Seeds the demo users on start-up of the dev app (never in tests). Passwords come from .env. */
@Component
@Profile("!test")
@Order(Ordered.LOWEST_PRECEDENCE - 10) // before the demo data runner, which needs these users
class DevUserSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevUserSeedRunner.class);

    private final UserSeeder seeder;
    private final String userPassword;
    private final String staffPassword;

    DevUserSeedRunner(
            UserSeeder seeder,
            @Value("${ledger.seed.user-password:}") String userPassword,
            @Value("${ledger.seed.staff-password:}") String staffPassword) {
        this.seeder = seeder;
        this.userPassword = userPassword;
        this.staffPassword = staffPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userPassword.isBlank() || staffPassword.isBlank()) {
            log.warn("Demo users not seeded: set LEDGER_SEED_USER_PASSWORD and LEDGER_SEED_STAFF_PASSWORD in .env");
            return;
        }
        int created = seeder.seed(userPassword, staffPassword);
        log.info("Demo users seeded: {} created ({} already existed)", created, UserSeeder.USERS.size() - created);
    }
}
