package io.github.ansonrock777.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ConnectException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.mock.web.MockHttpServletRequest;

/** Which failures are "busy, nothing was saved" (503) and which stay a 500. */
class ApiExceptionHandlerTest {

    @Test
    void noConnectionOrACancelledStatementIsBusy() {
        assertBusy(new SQLTransientConnectionException("pool exhausted"));
        // Hikari adds its last connection failure as the cause.
        assertBusy(new SQLTransientConnectionException("pool", new ConnectException("refused")));
        assertBusy(new SQLException("statement timeout", "57014"));
    }

    @Test
    void anyOtherDatabaseErrorIsNot() {
        assertThat(reply(new SQLException("connection lost", "08006"))).isEqualTo("500 null");
    }

    private static void assertBusy(SQLException cause) {
        assertThat(reply(cause)).isEqualTo("503 1");
    }

    private static String reply(SQLException cause) {
        var reply = new ApiExceptionHandler()
                .handleUnexpected(
                        new CannotGetJdbcConnectionException("wrapped", cause),
                        new MockHttpServletRequest("POST", "/transfers"));
        return reply.getStatusCode().value() + " " + reply.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
    }
}
