package com.ndeanka.inventory.me;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.util.List;
import java.util.UUID;

public record MeResponse(List<OrganizationMembership> organizations) {

  public record OrganizationMembership(UUID id, String name, MembershipRole role) {}
}
