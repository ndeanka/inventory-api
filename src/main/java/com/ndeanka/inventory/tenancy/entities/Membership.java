package com.ndeanka.inventory.tenancy.entities;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "memberships")
public class Membership {

  @EmbeddedId
  private MembershipId id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MembershipRole role;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MembershipStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public Membership(UUID organizationId, UUID userId, MembershipRole role) {
    this.id = new MembershipId(organizationId, userId);
    this.role = role;
    this.status = MembershipStatus.ACTIVE;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }
}
