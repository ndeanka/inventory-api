package com.ndeanka.inventory.tenancy;

import java.util.Optional;
import java.util.UUID;

public class TenantContextHolder {

  private final ThreadLocal<TenantContext> context = new ThreadLocal<>();

  public void set(TenantContext tenant) {
    context.set(tenant);
  }

  public void clear() {
    context.remove();
  }

  public Optional<TenantContext> current() {
    return Optional.ofNullable(context.get());
  }

  public TenantContext requireTenant() {
    return current()
        .orElseThrow(() -> new IllegalStateException("No organization is bound to this request"));
  }

  public UUID requireOrganizationId() {
    return requireTenant().organizationId();
  }
}
