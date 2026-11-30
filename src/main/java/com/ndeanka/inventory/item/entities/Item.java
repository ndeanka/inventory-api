package com.ndeanka.inventory.item.entities;

import com.ndeanka.inventory.common.AuditStamp;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "items")
public class Item extends AuditStamp {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Version
  @Column(nullable = false)
  private long version;

  @Column(name = "organization_id", nullable = false, updatable = false)
  private UUID organizationId;

  @Column(nullable = false, length = 64)
  private String sku;

  @Column(nullable = false, length = 200)
  private String name;

  @Column(name = "quantity_on_hand", nullable = false)
  private int quantityOnHand;

  @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
  private BigDecimal unitPrice;

  public static Item create(
      UUID organizationId,
      String sku,
      String name,
      int quantityOnHand,
      BigDecimal unitPrice,
      String actor) {
    Item item = new Item();
    item.organizationId = organizationId;
    item.sku = sku;
    item.name = name;
    item.quantityOnHand = quantityOnHand;
    item.unitPrice = unitPrice;
    item.markCreated(actor);
    return item;
  }

  public void update(
      String sku, String name, int quantityOnHand, BigDecimal unitPrice, String actor) {
    this.sku = sku;
    this.name = name;
    this.quantityOnHand = quantityOnHand;
    this.unitPrice = unitPrice;
    markUpdated(actor);
  }

  public void delete(String actor) {
    markDeleted(actor);
  }
}
