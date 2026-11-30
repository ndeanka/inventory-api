package com.ndeanka.inventory.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ndeanka.inventory.AbstractPostgresIT;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Checks the policies against the non-owner role, with no application code in between. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RowLevelSecurityTest extends AbstractPostgresIT {

  private static final UUID DEFAULT_ORGANIZATION =
      UUID.fromString("11111111-1111-4111-8111-111111111111");

  @Autowired private JdbcTemplate jdbc;

  private UUID otherOrganization;

  @BeforeEach
  void setUp() {
    otherOrganization = UUID.randomUUID();
    jdbc.update(
        "insert into organizations (id, name, status, created_at, updated_at)"
            + " values (?, 'Other pharmacy', 'ACTIVE', now(), now())",
        otherOrganization);
  }

  private void bind(UUID organizationId) {
    jdbc.queryForObject(
        "select set_config('app.current_org', ?, true)", String.class, organizationId.toString());
  }

  private UUID insertItem(UUID organizationId, String sku) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into items (id, organization_id, sku, name, quantity_on_hand, unit_price, created_at, updated_at)"
            + " values (?, ?, ?, 'Item', 1, 1.00, now(), now())",
        id,
        organizationId,
        sku);
    return id;
  }

  private int visibleItems(String sku) {
    return jdbc.queryForObject("select count(*) from items where sku = ?", Integer.class, sku);
  }

  @Test
  void writesFailWithoutAnOrganization() {
    assertThatThrownBy(() -> insertItem(DEFAULT_ORGANIZATION, "NO-ORG"))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void eachOrganizationSeesOnlyItsOwnItems() {
    bind(DEFAULT_ORGANIZATION);
    insertItem(DEFAULT_ORGANIZATION, "OWN-1");
    assertThat(visibleItems("OWN-1")).isEqualTo(1);

    bind(otherOrganization);
    assertThat(visibleItems("OWN-1")).isZero();
  }

  @Test
  void writingIntoAnotherOrganizationIsRejected() {
    bind(DEFAULT_ORGANIZATION);
    assertThatThrownBy(() -> insertItem(otherOrganization, "FOREIGN-1"))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void stockMovementsCannotBeChanged() {
    bind(DEFAULT_ORGANIZATION);
    UUID item = insertItem(DEFAULT_ORGANIZATION, "LEDGER-1");
    jdbc.update(
        "insert into stock_movements"
            + " (id, organization_id, item_id, delta, quantity_after, reason, actor, created_at)"
            + " values (?, ?, ?, 1, 1, 'OPENING', 'test', now())",
        UUID.randomUUID(),
        DEFAULT_ORGANIZATION,
        item);

    assertThatThrownBy(() -> jdbc.update("update stock_movements set delta = 2"))
        .hasMessageContaining("append-only");
  }
}
