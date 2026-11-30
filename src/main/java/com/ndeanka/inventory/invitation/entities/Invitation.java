package com.ndeanka.inventory.invitation.entities;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "invitations")
public class Invitation {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "organization_id", nullable = false, updatable = false)
  private UUID organizationId;

  @Column(nullable = false, length = 320)
  private String email;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MembershipRole role;

  @Column(name = "token_hash", nullable = false, unique = true, length = 64)
  private String tokenHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private InvitationStatus status;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "accepted_at")
  private Instant acceptedAt;

  @Column(name = "invited_by", nullable = false, length = 200)
  private String invitedBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version
  private long version;

  public Invitation(
      UUID organizationId,
      String email,
      MembershipRole role,
      String tokenHash,
      String invitedBy,
      Instant expiresAt) {
    this.organizationId = organizationId;
    this.email = email;
    this.role = role;
    this.tokenHash = tokenHash;
    this.status = InvitationStatus.PENDING;
    this.expiresAt = expiresAt;
    this.invitedBy = invitedBy;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public boolean isPendingAt(Instant now) {
    return status == InvitationStatus.PENDING && expiresAt.isAfter(now);
  }

  public void accept(Instant now) {
    status = InvitationStatus.ACCEPTED;
    acceptedAt = now;
    updatedAt = now;
  }

  public void revoke() {
    if (status != InvitationStatus.PENDING) {
      throw new ConflictException("Only pending invitations can be revoked");
    }
    status = InvitationStatus.REVOKED;
    updatedAt = Instant.now();
  }
}
