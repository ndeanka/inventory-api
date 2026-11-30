package com.ndeanka.inventory.me;

import com.ndeanka.inventory.tenancy.entities.AppUser;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.Organization;
import com.ndeanka.inventory.tenancy.entities.OrganizationStatus;
import com.ndeanka.inventory.tenancy.entities.MembershipStatus;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import com.ndeanka.inventory.tenancy.repositories.OrganizationRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lists the organizations a signed-in user can act in. Users without an invitation get an empty list. */
@Service
@RequiredArgsConstructor
public class MeService {

  private final AppUserRepository users;
  private final MembershipRepository memberships;
  private final OrganizationRepository organizations;

  @Transactional(readOnly = true)
  public MeResponse current(String subject) {
    return users
        .findByIdpSubject(subject)
        .map(user -> new MeResponse(activeOrganizations(user)))
        .orElseGet(() -> new MeResponse(List.of()));
  }

  private List<MeResponse.OrganizationMembership> activeOrganizations(AppUser user) {
    List<Membership> active =
        memberships.findByIdUserIdAndStatus(user.getId(), MembershipStatus.ACTIVE);
    Map<UUID, Organization> byId =
        organizations.findAllById(
                active.stream().map(membership -> membership.getId().getOrganizationId()).toList())
            .stream()
            .filter(organization -> organization.getStatus() == OrganizationStatus.ACTIVE)
            .collect(Collectors.toMap(Organization::getId, Function.identity()));
    return active.stream()
        .filter(membership -> byId.containsKey(membership.getId().getOrganizationId()))
        .map(
            membership -> {
              Organization organization = byId.get(membership.getId().getOrganizationId());
              return new MeResponse.OrganizationMembership(
                  organization.getId(), organization.getName(), membership.getRole());
            })
        .sorted(Comparator.comparing(MeResponse.OrganizationMembership::name))
        .toList();
  }
}
