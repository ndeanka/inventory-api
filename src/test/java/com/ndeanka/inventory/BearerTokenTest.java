package com.ndeanka.inventory;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ndeanka.inventory.config.TestJwtConfig;
import com.ndeanka.inventory.tenancy.TenantResolutionFilter;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Real bearer tokens through the resource server; the other API tests use {@code jwt()} instead. */
class BearerTokenTest extends AbstractApiTest {

  private static final SecretKey OTHER_KEY =
      new SecretKeySpec(
          "another-signing-key-that-is-not-the-test-key".getBytes(StandardCharsets.UTF_8),
          "HmacSHA256");

  @Value("${app.security.jwt.issuer}")
  private String issuer;

  @Value("${app.security.jwt.audience}")
  private String audience;

  @Test
  void validTokenForThisApiIsAccepted() throws Exception {
    UUID organization = newOrganization(MembershipRole.VIEWER);

    mockMvc
        .perform(
            get(ITEMS)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(TestJwtConfig.SIGNING_KEY, audience))
                .header(TenantResolutionFilter.ORGANIZATION_HEADER, organization.toString()))
        .andExpect(status().isOk());
  }

  @Test
  void tokenIssuedForAnotherApiIsRejected() throws Exception {
    mockMvc
        .perform(
            get(ITEMS)
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + token(TestJwtConfig.SIGNING_KEY, "https://other.example"))
                .header(TenantResolutionFilter.ORGANIZATION_HEADER, UUID.randomUUID().toString()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void tokenWithAForgedSignatureIsRejected() throws Exception {
    mockMvc
        .perform(
            get(ITEMS)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(OTHER_KEY, audience))
                .header(TenantResolutionFilter.ORGANIZATION_HEADER, UUID.randomUUID().toString()))
        .andExpect(status().isUnauthorized());
  }

  private String token(SecretKey key, String tokenAudience) {
    Instant now = Instant.now();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .audience(List.of(tokenAudience))
            .subject(actorSubject)
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();
    JwtEncoderParameters parameters =
        JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims);
    return new NimbusJwtEncoder(new ImmutableSecret<>(key)).encode(parameters).getTokenValue();
  }
}
