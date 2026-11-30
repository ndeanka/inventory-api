package com.ndeanka.inventory.invitation.repositories;

import com.ndeanka.inventory.invitation.entities.Invitation;
import com.ndeanka.inventory.invitation.entities.InvitationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

  Optional<Invitation> findByIdAndOrganizationId(UUID id, UUID organizationId);

  Optional<Invitation> findByTokenHash(String tokenHash);

  List<Invitation> findByOrganizationIdAndEmailAndStatus(
      UUID organizationId, String email, InvitationStatus status);

  List<Invitation> findByOrganizationIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
      UUID organizationId, InvitationStatus status, Instant now);
}
