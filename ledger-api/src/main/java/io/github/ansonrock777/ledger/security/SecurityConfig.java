package io.github.ansonrock777.ledger.security;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Authentication: HTTP Basic, checked against BCrypt hashes in the users table, on every request
 * (no session, no cookie). Authorisation: roles here by URL; ownership of an account is checked in
 * the controllers, because only they know which account a request touches.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        // 401 as ProblemDetail and WITHOUT "WWW-Authenticate: Basic": that header makes a browser
        // show its login box and then attach the cached credentials to every request, cross-site
        // ones included (which would make CSRF possible). Clients send the Basic header themselves.
        AuthenticationEntryPoint unauthorized = (request, response, e) -> {
            if (e instanceof AuthenticationServiceException) {
                // The users table could not be read. A 401 would tell the caller the password is
                // wrong and make the review UI sign out. ApiExceptionHandler never sees this one.
                log.error("Login check failed on {} {}", request.getMethod(), request.getRequestURI(), e);
                response.setHeader(HttpHeaders.RETRY_AFTER, "1");
                problem(response, 503, "Busy", "The login could not be checked and nothing was saved. Try again.");
            } else {
                problem(response, 401, "Unauthorized", "Log in with HTTP Basic.");
            }
        };
        AccessDeniedHandler forbidden =
                (request, response, e) -> problem(response, 403, "Forbidden", "You are not allowed to do this.");
        http.authorizeHttpRequests(auth -> auth.requestMatchers(
                                "/actuator/health", "/error", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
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
                // The review UI runs on another origin (M8.1); see corsConfigurationSource below.
                .cors(Customizer.withDefaults())
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // No session cookie and no browser-cached Basic credentials (see above), so a forged
                // cross-site request carries no credentials: CSRF tokens would protect nothing.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /**
     * CORS: only the review UI's origin may call the API from a browser. The UI sends the Basic
     * header itself (credentials kept in memory), so no cookies and no allowCredentials.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${ledger.ui.origin:http://localhost:3000}") String uiOrigin) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(uiOrigin));
        cors.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        cors.setExposedHeaders(List.of("Location", "Idempotent-Replayed", "X-Request-Id", "Retry-After"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    /** The OpenAPI document says how to log in, so Swagger UI and generated clients know too. */
    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Ledger API")
                        .version("0.1.0")
                        .description("Double-entry ledger with reconciliation."))
                .components(new Components()
                        .addSecuritySchemes(
                                "basic",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("basic")))
                .addSecurityItem(new SecurityRequirement().addList("basic"));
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
        return username -> {
            if (username.indexOf('\0') >= 0) { // Postgres text cannot hold it, so no user has it
                throw new UsernameNotFoundException("unknown user");
            }
            return jdbc.sql("SELECT id, username, password_hash, role FROM users WHERE username = :u")
                    .param("u", username)
                    .query((rs, n) -> new LedgerUser(
                            rs.getLong("id"),
                            rs.getString("username"),
                            rs.getString("password_hash"),
                            rs.getString("role")))
                    .optional()
                    .orElseThrow(() -> new UsernameNotFoundException("unknown user"));
        };
    }
}
