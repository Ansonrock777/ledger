package io.github.ansonrock777.ledger;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class LedgerApplication {

    public static void main(String[] args) {
        // The JVM runs in UTC (D-021): stored times are UTC, and the Postgres JDBC driver sends the
        // JVM zone at login. On Windows Java maps IST to "Asia/Calcutta", an alias the postgres:18
        // Docker image rejects (its Debian tzdata has no legacy links).
        // Asia/Kolkata is applied only where the business day matters (as-of balances, M4.4).
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(LedgerApplication.class, args);
    }
}
