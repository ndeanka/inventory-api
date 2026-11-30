package com.ndeanka.inventory.config;

import java.net.URI;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Validates access tokens from any OIDC provider. The signing keys are fetched lazily from the
 * issuer's JWKS, so the application starts without the provider being reachable.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
class JwtConfig {

  private static final String JWKS_PATH = ".well-known/jwks.json";

  @Bean
  JwtDecoder jwtDecoder(JwtProperties properties) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(URI.create(properties.issuer()).resolve(JWKS_PATH).toString())
            .build();
    decoder.setJwtValidator(tokenValidator(properties.issuer(), properties.audience()));
    return decoder;
  }

  static OAuth2TokenValidator<Jwt> tokenValidator(String issuer, String audience) {
    return new DelegatingOAuth2TokenValidator<>(
        JwtValidators.createDefaultWithIssuer(issuer), audienceValidator(audience));
  }

  private static OAuth2TokenValidator<Jwt> audienceValidator(String audience) {
    return token ->
        token.getAudience().contains(audience)
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "The aud claim does not match this API", null));
  }
}
