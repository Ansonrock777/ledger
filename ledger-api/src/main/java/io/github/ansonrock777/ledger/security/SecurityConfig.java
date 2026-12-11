package io.github.ansonrock777.ledger.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Authentication: HTTP Basic, checked against BCrypt hashes in the users table, on every request
 * (no session, no cookie). Authorisation: roles here by URL; ownership of an account is checked in
 * the controllers, because only they know which account a request touches.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        // 401 as ProblemDetail and WITHOUT "WWW-Authenticate: Basic": that header makes a browser
        // show its login box and then attach the cached credentials to every request, cross-site
        // ones included (which would make CSRF possible). Clients send the Basic header themselves.
        AuthenticationEntryPoint unauthorized =
                (request, response, e) -> problem(response, 401, "Unauthorized", "Log in with HTTP Basic.");
        AccessDeniedHandler forbidden =
                (request, response, e) -> problem(response, 403, "Forbidden", "You are not allowed to do this.");
        http.authorizeHttpRequests(auth -> auth.requestMatchers("/actuator/health", "/error")
                        .permitAll()
                        .requestMatchers("/admin/**", "/actuator/**")
                        .hasRole("STAFF")
                        .requestMatchers(HttpMethod.POST, "/deposits", "/withdrawals", "/transfers/*/reverse")
                        .hasRole("STAFF")
                        // Reconciliation is back-office work (M5-M7).
                        .requestMatchers("/statements/**", "/reconciliations/**", "/breaks/**", "/matches/**")
                        .hasRole("STAFF")
                        .anyRequest()
                        .authenticated())
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // No session cookie and no browser-cached Basic credentials (see above), so a forged
                // cross-site request carries no credentials: CSRF tokens would protect nothing.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /** Fixed text only (no request data), so building the JSON by hand is safe. */
    private static void problem(HttpServletResponse response, int status, String title, String detail)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.getWriter()
                .write("{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}"
                        .formatted(title, status, detail));
    }

    @Bean
    UserDetailsService users(JdbcClient jdbc) {
        return username -> jdbc.sql("SELECT id, username, password_hash, role FROM users WHERE username = :u")
                .param("u", username)
                .query((rs, n) -> new LedgerUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        rs.getString("role")))
                .optional()
                .orElseThrow(() -> new UsernameNotFoundException("unknown user"));
    }
}
