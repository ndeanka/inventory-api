package com.ndeanka.inventory.member;

import com.ndeanka.inventory.tenancy.TenantContextHolder;
import com.ndeanka.inventory.tenancy.entities.AppUser;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everyone in the bound organization, including suspended members, oldest first. */
@Service
@RequiredArgsConstructor
public class MemberService {

  private final MembershipRepository memberships;
  private final AppUserRepository users;
  private final TenantContextHolder tenants;

  @Transactional(readOnly = true)
  @PreAuthorize("@access.can('MEMBER_MANAGE')")
  public List<MemberResponse> list() {
    List<Membership> rows = memberships.findByIdOrganizationId(tenants.requireOrganizationId());
    Map<UUID, AppUser> usersById =
        users.findAllById(rows.stream().map(row -> row.getId().getUserId()).toList()).stream()
            .collect(Collectors.toMap(AppUser::getId, Function.identity()));
    return rows.stream()
        .map(
            row ->
                new MemberResponse(
                    row.getId().getUserId(),
                    usersById.get(row.getId().getUserId()).getEmail(),
                    row.getRole(),
                    row.getStatus(),
                    row.getCreatedAt()))
        .sorted(Comparator.comparing(MemberResponse::joinedAt))
        .toList();
  }
}
