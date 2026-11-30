package com.ndeanka.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where access tokens come from and which claims carry the verified email used to accept invitations. */
@ConfigurationProperties("app.security.jwt")
public record JwtProperties(
    String issuer, String audience, String emailClaim, String emailVerifiedClaim) {}
