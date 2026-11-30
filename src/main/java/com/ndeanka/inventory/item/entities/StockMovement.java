package com.ndeanka.inventory.item.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One append-only ledger row per quantity change. The database rejects UPDATE and DELETE. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "stock_movements")
public class StockMovement {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "organization_id", nullable = false, updatable = false)
  private UUID organizationId;

  @Column(name = "item_id", nullable = false, updatable = false)
  private UUID itemId;

  @Column(nullable = false, updatable = false)
  private int delta;

  @Column(name = "quantity_after", nullable = false, updatable = false)
  private int quantityAfter;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32, updatable = false)
  private StockMovementReason reason;

  @Column(nullable = false, length = 100, updatable = false)
  private String actor;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  private StockMovement(
      UUID organizationId,
      UUID itemId,
      int delta,
      int quantityAfter,
      StockMovementReason reason,
      String actor) {
    this.organizationId = organizationId;
    this.itemId = itemId;
    this.delta = delta;
    this.quantityAfter = quantityAfter;
    this.reason = reason;
    this.actor = actor;
    this.createdAt = Instant.now();
  }

  public static StockMovement of(
      UUID organizationId,
      UUID itemId,
      int delta,
      int quantityAfter,
      StockMovementReason reason,
      String actor) {
    return new StockMovement(organizationId, itemId, delta, quantityAfter, reason, actor);
  }
}
