package com.ndeanka.inventory.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Instant;
import lombok.Getter;

/** Who and when for every row, including soft deletion. Actors are authenticated usernames. */
@Getter
@MappedSuperclass
public abstract class AuditStamp {

  @Column(name = "created_by", length = 100)
  private String createdBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_by", length = 100)
  private String updatedBy;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "deleted_by", length = 100)
  private String deletedBy;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @PrePersist
  void auditOnCreate() {
    Instant now = Instant.now();
    createdAt = now;
    updatedAt = now;
    if (updatedBy == null) {
      updatedBy = createdBy;
    }
  }

  @PreUpdate
  void auditOnUpdate() {
    updatedAt = Instant.now();
  }

  protected void markCreated(String actor) {
    this.createdBy = actor;
    this.updatedBy = actor;
  }

  protected void markUpdated(String actor) {
    this.updatedBy = actor;
  }

  protected void markDeleted(String actor) {
    this.deletedBy = actor;
    this.deletedAt = Instant.now();
    this.updatedBy = actor;
  }

  public boolean isDeleted() {
    return deletedAt != null;
  }
}
