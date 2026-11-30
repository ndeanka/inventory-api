package com.ndeanka.inventory.invitation.services;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Fails closed until an email provider is chosen: an invitation nobody receives is never stored.
 * Remove this bean when a provider implementation is added.
 */
@Component
class UnconfiguredInvitationMailer implements InvitationMailer {

  @Override
  public void send(InvitationMail mail) {
    throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE, "Invitation email is not configured");
  }
}
