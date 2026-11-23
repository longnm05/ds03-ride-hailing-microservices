package com.ds03.trip.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain chain(HttpSecurity http,
            @Value("${app.security.jwt-secret}") String secret,
            @Value("${app.security.internal-key}") String internalKey) throws Exception {
        return http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/**", "/error").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/trips/*/driver-assignment").hasRole("SERVICE")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/trips/*/no-driver").hasRole("SERVICE")
                        .requestMatchers(HttpMethod.POST, "/api/v1/trips").hasRole("PASSENGER")
                        .requestMatchers("/api/v1/trips/driver/**", "/api/v1/trips/*/accept",
                                "/api/v1/trips/*/reject", "/api/v1/trips/*/complete").hasRole("DRIVER")
                        .requestMatchers("/api/v1/trips/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtFilter(secret, internalKey), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private static class JwtFilter extends OncePerRequestFilter {
        private final String secret;
        private final String internalKey;

        JwtFilter(String secret, String internalKey) {
            this.secret = secret;
            this.internalKey = internalKey;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                FilterChain chain) throws ServletException, IOException {
            if (internalKey.equals(request.getHeader("X-Internal-Service-Key"))) {
                authenticate("service", "SERVICE");
            } else {
                String header = request.getHeader("Authorization");
                if (header != null && header.startsWith("Bearer ")) {
                    try {
                        var claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                                .build().parseSignedClaims(header.substring(7)).getPayload();
                        authenticate(claims.get("userId", String.class), claims.get("role", String.class));
                    } catch (RuntimeException ex) {
                        response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                        return;
                    }
                }
            }
            chain.doFilter(request, response);
        }

        private void authenticate(String name, String role) {
            if (name != null && role != null) {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                        name, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
            }
        }
    }
}
