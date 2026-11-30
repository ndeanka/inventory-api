package com.ndeanka.inventory.tenancy;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Exposed to {@code @PreAuthorize} as {@code @access}; checks the role of the bound organization. */
@Component("access")
@RequiredArgsConstructor
public class AccessChecker {

  private final TenantContextHolder tenants;

  public boolean can(String permission) {
    return currentlyGrants(Permission.valueOf(permission));
  }

  public void require(Permission permission) {
    if (!currentlyGrants(permission)) {
      throw new AccessDeniedException("Missing permission " + permission);
    }
  }

  private boolean currentlyGrants(Permission permission) {
    return tenants
        .current()
        .map(tenant -> tenant.role().grants(permission))
        .orElse(false);
  }
}
