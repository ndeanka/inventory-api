package com.ndeanka.inventory.invitation.services;

import com.ndeanka.inventory.invitation.dtos.AcceptInvitationRequest;
import com.ndeanka.inventory.invitation.dtos.AcceptedInvitationResponse;
import com.ndeanka.inventory.invitation.dtos.CreateInvitationRequest;
import com.ndeanka.inventory.invitation.dtos.InvitationResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

public interface InvitationService {

  List<InvitationResponse> listPending();

  /** Inviting an email again revokes the earlier pending invitation for it. */
  InvitationResponse create(CreateInvitationRequest request, String actor);

  void revoke(UUID id);

  /** The identity must carry a verified email equal to the invited address. */
  AcceptedInvitationResponse accept(AcceptInvitationRequest request, Jwt identity);
}
