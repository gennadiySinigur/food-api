package com.gennadiysinigur.foodapi.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Every /api request except GET /api/health needs an Auth0 access token issued
 * for this API (issuer and audience are checked). Without one the API answers 401,
 * see {@link LoginNeeded}.
 */
@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, LoginNeeded loginNeeded) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(loginNeeded))
                .oauth2ResourceServer(oauth -> oauth
                        .authenticationEntryPoint(loginNeeded)
                        .jwt(Customizer.withDefaults()));
        return http.build();
    }

    /**
     * Keys are fetched from Auth0 on the first request, not at start-up,
     * so the app also starts without network access.
     */
    @Bean
    JwtDecoder jwtDecoder(
            @Value("${app.auth0.issuer}") String issuer,
            @Value("${app.auth0.audience}") String audience
    ) {
        String normalizedIssuer = issuer.endsWith("/") ? issuer : issuer + "/";
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withJwkSetUri(normalizedIssuer + ".well-known/jwks.json")
                .build();
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(normalizedIssuer),
                new AudienceValidator(audience));
        decoder.setJwtValidator(validator);
        return decoder;
    }
}
