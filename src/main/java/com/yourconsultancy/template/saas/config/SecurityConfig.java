package com.yourconsultancy.template.saas.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Security configuration.
 *
 * <p>Two modes:
 * <ul>
 *   <li><b>Production / staging</b>: validates JWTs from Keycloak. Public
 *       endpoints (landing pages, health, static assets) are open; everything
 *       under /api/** requires authentication.
 *   <li><b>Local dev (app.auth.disabled=true)</b>: permits all requests so
 *       you can develop without Keycloak running.
 * </ul>
 *
 * <p>Realm roles from Keycloak are mapped to Spring Security authorities
 * with a "ROLE_" prefix (so @PreAuthorize("hasRole('ADMIN')") works).
 */
@Configuration
public class SecurityConfig {

    private final AppProperties props;

    public SecurityConfig(AppProperties props) {
        this.props = props;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        // Common config
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (props.auth().disabled()) {
            // Dev mode — wide open. NEVER ship to production this way.
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        http.authorizeHttpRequests(auth -> auth
                // Public landing + static
                .requestMatchers("/", "/css/**", "/js/**", "/img/**", "/favicon.ico").permitAll()
                // Public API endpoints (e.g., contact form, public lookups)
                .requestMatchers("/api/public/**").permitAll()
                // Actuator: health is public, others require admin role
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                // Everything else under /api requires auth
                .requestMatchers("/api/**").authenticated()
                // Catch-all
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            );

        return http.build();
    }

    @Bean
    public JwtDecoder jwtDecoder(@org.springframework.beans.factory.annotation.Value(
            "${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer) {
        return JwtDecoders.fromIssuerLocation(issuer);
    }

    /**
     * Map Keycloak's nested realm-roles claim into Spring Security authorities.
     * Keycloak issues realm roles under {@code realm_access.roles}.
     */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        var scopesConverter = new JwtGrantedAuthoritiesConverter();
        scopesConverter.setAuthorityPrefix("SCOPE_");

        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Collection<org.springframework.security.core.GrantedAuthority> scopes =
                    scopesConverter.convert(jwt);

            @SuppressWarnings("unchecked")
            Map<String, Object> realmAccess =
                    (Map<String, Object>) jwt.getClaims().getOrDefault("realm_access", Map.of());
            @SuppressWarnings("unchecked")
            List<String> roles = (List<String>) realmAccess.getOrDefault("roles", List.of());

            return Stream.concat(
                    scopes == null ? Stream.empty() : scopes.stream(),
                    roles.stream().map(r ->
                            (org.springframework.security.core.GrantedAuthority)
                                    new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + r))
            ).toList();
        });
        return converter;
    }
}
