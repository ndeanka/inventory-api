package com.ndeanka.inventory.config;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Verifies HS256 tokens signed with {@link #SIGNING_KEY} so tests never reach a real provider. */
@TestConfiguration(proxyBeanMethods = false)
public class TestJwtConfig {

  public static final SecretKey SIGNING_KEY =
      new SecretKeySpec(
          "test-only-signing-key-that-is-at-least-256-bits".getBytes(StandardCharsets.UTF_8),
          "HmacSHA256");

  @Bean
  @Primary
  JwtDecoder testJwtDecoder(
      @Value("${app.security.jwt.issuer}") String issuer,
      @Value("${app.security.jwt.audience}") String audience) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(SIGNING_KEY).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(JwtConfig.tokenValidator(issuer, audience));
    return decoder;
  }
}
