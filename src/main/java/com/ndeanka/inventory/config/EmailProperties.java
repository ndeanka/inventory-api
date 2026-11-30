package com.ndeanka.inventory.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Sender address, Postmark server token, and the admin page that accepts invitations. */
@ConfigurationProperties("app.email")
public record EmailProperties(String from, String postmarkServerToken, String invitationAcceptUrl) {}
