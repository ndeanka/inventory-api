package com.ndeanka.inventory.invitation.controllers;

import com.ndeanka.inventory.invitation.dtos.AcceptInvitationRequest;
import com.ndeanka.inventory.invitation.dtos.AcceptedInvitationResponse;
import com.ndeanka.inventory.invitation.dtos.CreateInvitationRequest;
import com.ndeanka.inventory.invitation.dtos.InvitationResponse;
import com.ndeanka.inventory.invitation.services.InvitationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/invitations")
@Tag(name = "Invitations", description = "Invite-only onboarding")
public class InvitationController {

  private final InvitationService invitations;

  @GetMapping
  @Operation(summary = "List pending invitations for the organization")
  public List<InvitationResponse> pending() {
    return invitations.listPending();
  }

  @PostMapping
  @Operation(summary = "Invite an email address; the link is emailed, never returned")
  public ResponseEntity<InvitationResponse> create(
      @Valid @RequestBody CreateInvitationRequest request, Principal principal) {
    InvitationResponse created = invitations.create(request, principal.getName());
    return ResponseEntity.created(URI.create("/api/v1/invitations/" + created.id())).body(created);
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Revoke a pending invitation")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revoke(@PathVariable UUID id) {
    invitations.revoke(id);
  }

  @PostMapping("/accept")
  @Operation(summary = "Accept an invitation with the token from the email")
  public AcceptedInvitationResponse accept(
      @Valid @RequestBody AcceptInvitationRequest request, @AuthenticationPrincipal Jwt identity) {
    return invitations.accept(request, identity);
  }
}
