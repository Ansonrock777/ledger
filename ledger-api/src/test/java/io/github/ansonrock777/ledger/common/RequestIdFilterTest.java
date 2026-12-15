package io.github.ansonrock777.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith(OutputCaptureExtension.class)
class RequestIdFilterTest {

    @Test
    void aRequestThatBlowsUpIsNotLoggedAsA200(CapturedOutput output) {
        var request = new MockHttpServletRequest("GET", "/boom");
        assertThatThrownBy(() -> new RequestIdFilter().doFilter(request, new MockHttpServletResponse(), (q, r) -> {
                    throw new ServletException("broken pipe");
                }))
                .isInstanceOf(ServletException.class);

        assertThat(output.getAll()).contains("GET /boom failed").doesNotContain("-> 200");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
