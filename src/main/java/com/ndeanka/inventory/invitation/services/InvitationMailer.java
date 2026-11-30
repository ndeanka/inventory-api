package com.ndeanka.inventory.invitation.services;

/** Delivers invitation links. Implementations throw when delivery fails, which rolls back the invitation. */
public interface InvitationMailer {

  void send(InvitationMail mail);
}
