package com.ndeanka.inventory.tenancy.entities;

import com.ndeanka.inventory.tenancy.Permission;
import java.util.EnumSet;
import java.util.Set;

/** Each role carries the permissions it grants; checked by {@code AccessChecker}. */
public enum MembershipRole {
  OWNER(EnumSet.allOf(Permission.class)),
  MANAGER(EnumSet.of(Permission.ITEM_READ, Permission.ITEM_WRITE, Permission.STOCK_ADJUST, Permission.MEMBER_INVITE)),
  PHARMACIST(EnumSet.of(Permission.ITEM_READ, Permission.ITEM_WRITE, Permission.STOCK_ADJUST)),
  STAFF(EnumSet.of(Permission.ITEM_READ, Permission.STOCK_ADJUST)),
  VIEWER(EnumSet.of(Permission.ITEM_READ));

  private final Set<Permission> permissions;

  MembershipRole(Set<Permission> permissions) {
    this.permissions = Set.copyOf(permissions);
  }

  public boolean grants(Permission permission) {
    return permissions.contains(permission);
  }
}
