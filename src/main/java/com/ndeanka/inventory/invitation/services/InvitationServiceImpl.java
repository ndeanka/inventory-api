package com.ndeanka.inventory.invitation.services;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.common.ResourceNotFoundException;
import com.ndeanka.inventory.config.JwtProperties;
import com.ndeanka.inventory.invitation.dtos.AcceptInvitationRequest;
import com.ndeanka.inventory.invitation.dtos.AcceptedInvitationResponse;
import com.ndeanka.inventory.invitation.dtos.CreateInvitationRequest;
import com.ndeanka.inventory.invitation.dtos.InvitationResponse;
import com.ndeanka.inventory.invitation.entities.Invitation;
import com.ndeanka.inventory.invitation.entities.InvitationStatus;
import com.ndeanka.inventory.invitation.repositories.InvitationRepository;
import com.ndeanka.inventory.tenancy.TenantContext;
import com.ndeanka.inventory.tenancy.TenantContextHolder;
import com.ndeanka.inventory.tenancy.entities.AppUser;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.MembershipId;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import com.ndeanka.inventory.tenancy.entities.Organization;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import com.ndeanka.inventory.tenancy.repositories.OrganizationRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InvitationServiceImpl implements InvitationService {

  static final Duration VALIDITY = Duration.ofDays(7);
  private static final String NOT_USABLE = "This invitation is invalid, expired or already used";

  private final InvitationRepository invitations;
  private final OrganizationRepository organizations;
  private final AppUserRepository users;
  private final MembershipRepository memberships;
  private final TenantContextHolder tenants;
  private final InvitationMailer mailer;
  private final JwtProperties jwt;

  @Override
  @Transactional(readOnly = true)
  @PreAuthorize("@access.can('MEMBER_MANAGE')")
  public List<InvitationResponse> listPending() {
    return invitations
        .findByOrganizationIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            tenants.requireOrganizationId(), InvitationStatus.PENDING, Instant.now())
        .stream()
        .map(InvitationResponse::from)
        .toList();
  }

  @Override
  @Transactional
  @PreAuthorize("@access.can('MEMBER_MANAGE')")
  public InvitationResponse create(CreateInvitationRequest request, String actor) {
    TenantContext tenant = tenants.requireTenant();
    if (request.role() == MembershipRole.OWNER && tenant.role() != MembershipRole.OWNER) {
      throw new AccessDeniedException("Only an owner can invite an owner");
    }
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    invitations
        .findByOrganizationIdAndEmailAndStatus(tenant.organizationId(), email, InvitationStatus.PENDING)
        .forEach(Invitation::revoke);
    // Hibernate runs inserts before updates, so the revocation must reach the database first
    // or the new pending row violates the one-pending-per-email index.
    invitations.flush();

    InvitationTokens.Issued token = InvitationTokens.issue();
    Invitation invitation =
        invitations.saveAndFlush(
            new Invitation(
                tenant.organizationId(),
                email,
                request.role(),
                token.tokenHash(),
                actor,
                Instant.now().plus(VALIDITY)));
    mailer.send(
        new InvitationMail(
            email, organizationName(tenant.organizationId()), request.role(), token.rawToken()));
    return InvitationResponse.from(invitation);
  }

  @Override
  @Transactional
  @PreAuthorize("@access.can('MEMBER_MANAGE')")
  public void revoke(UUID id) {
    Invitation invitation =
        invitations
            .findByIdAndOrganizationId(id, tenants.requireOrganizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
    invitation.revoke();
  }

  @Override
  @Transactional
  public AcceptedInvitationResponse accept(AcceptInvitationRequest request, Jwt identity) {
    Instant now = Instant.now();
    Invitation invitation =
        invitations
            .findByTokenHash(InvitationTokens.hash(request.token()))
            .filter(candidate -> candidate.isPendingAt(now))
            .orElseThrow(() -> new ResourceNotFoundException(NOT_USABLE));
    String email = verifiedEmail(identity);
    if (!email.equals(invitation.getEmail())) {
      throw new AccessDeniedException("This invitation was sent to a different email address");
    }

    AppUser user =
        users
            .findByIdpSubject(identity.getSubject())
            .orElseGet(() -> users.save(new AppUser(identity.getSubject(), email)));
    UUID organizationId = invitation.getOrganizationId();
    if (memberships.existsById(new MembershipId(organizationId, user.getId()))) {
      throw new ConflictException("You are already a member of this organization");
    }
    memberships.save(new Membership(organizationId, user.getId(), invitation.getRole()));
    invitation.accept(now);
    return new AcceptedInvitationResponse(organizationId, invitation.getRole());
  }

  private String verifiedEmail(Jwt identity) {
    String email = identity.getClaimAsString(jwt.emailClaim());
    if (email == null || !Boolean.TRUE.equals(identity.getClaim(jwt.emailVerifiedClaim()))) {
      throw new AccessDeniedException("Verify your email address with your identity provider first");
    }
    return email.trim().toLowerCase(Locale.ROOT);
  }

  private String organizationName(UUID organizationId) {
    return organizations
        .findById(organizationId)
        .map(Organization::getName)
        .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
  }
}
