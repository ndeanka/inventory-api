package com.ndeanka.inventory.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.access.AccessDeniedException;

class AccessCheckerTest {

  private final TenantContextHolder tenants = new TenantContextHolder();
  private final AccessChecker access = new AccessChecker(tenants);

  @AfterEach
  void unbind() {
    tenants.clear();
  }

  private void bind(MembershipRole role) {
    tenants.set(new TenantContext(UUID.randomUUID(), UUID.randomUUID(), role));
  }

  @Test
  void deniesEverythingWithoutAnOrganization() {
    assertThat(access.can("ITEM_READ")).isFalse();
  }

  @ParameterizedTest
  @CsvSource({
    "OWNER, ITEM_WRITE, true",
    "OWNER, STOCK_ADJUST, true",
    "MANAGER, ITEM_WRITE, true",
    "PHARMACIST, STOCK_ADJUST, true",
    "STAFF, ITEM_WRITE, false",
    "STAFF, STOCK_ADJUST, true",
    "VIEWER, ITEM_READ, true",
    "VIEWER, STOCK_ADJUST, false"
  })
  void checksThePermissionOfTheBoundRole(MembershipRole role, String permission, boolean granted) {
    bind(role);

    assertThat(access.can(permission)).isEqualTo(granted);
  }

  @Test
  void requireThrowsWhenTheRoleLacksThePermission() {
    bind(MembershipRole.VIEWER);

    assertThatThrownBy(() -> access.require(Permission.ITEM_WRITE))
        .isInstanceOf(AccessDeniedException.class);
  }
}
