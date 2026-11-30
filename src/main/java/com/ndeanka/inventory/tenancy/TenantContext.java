package com.ndeanka.inventory.tenancy;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.util.UUID;

/** The organization and role that the current request acts under. */
public record TenantContext(UUID organizationId, UUID userId, MembershipRole role) {}
