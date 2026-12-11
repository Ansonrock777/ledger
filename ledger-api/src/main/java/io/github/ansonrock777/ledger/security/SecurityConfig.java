package io.github.ansonrock777.ledger.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Authentication: HTTP Basic, checked against BCrypt hashes in the users table, on every request
 * (no session, no cookie). Authorisation: roles here by URL; ownership of an account is checked in
 * the controllers, because only they know which account a request touches.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.requestMatchers("/actuator/health", "/error")
                        .permitAll()
                        .requestMatchers("/admin/**")
                        .hasRole("STAFF")
                        .anyRequest()
                        .authenticated())
                .httpBasic(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF needs a browser that sends credentials by itself (a cookie). Basic credentials
                // are added by our own code to each request, so a forged cross-site request has none.
                .csrf(csrf -> csrf.disable());
        return http.build();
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
