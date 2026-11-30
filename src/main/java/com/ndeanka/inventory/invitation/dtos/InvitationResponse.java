package com.ndeanka.inventory.invitation.dtos;

import com.ndeanka.inventory.invitation.entities.Invitation;
import com.ndeanka.inventory.invitation.entities.InvitationStatus;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.time.Instant;
import java.util.UUID;

/** Never carries the invitation token; that only travels in the email. */
public record InvitationResponse(
    UUID id, String email, MembershipRole role, InvitationStatus status, Instant expiresAt) {

  public static InvitationResponse from(Invitation invitation) {
    return new InvitationResponse(
        invitation.getId(),
        invitation.getEmail(),
        invitation.getRole(),
        invitation.getStatus(),
        invitation.getExpiresAt());
  }
}
