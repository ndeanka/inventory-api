package com.ndeanka.inventory.tenancy.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A person who can sign in. {@code idpSubject} is the identity provider's stable user id. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "users")
public class AppUser {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "idp_subject", nullable = false, unique = true, length = 200)
  private String idpSubject;

  @Column(length = 320)
  private String email;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public AppUser(String idpSubject, String email) {
    this.idpSubject = idpSubject;
    this.email = email;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }
}
