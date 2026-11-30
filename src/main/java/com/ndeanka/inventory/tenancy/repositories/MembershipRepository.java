package com.ndeanka.inventory.tenancy.repositories;

import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.MembershipId;
import com.ndeanka.inventory.tenancy.entities.MembershipStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MembershipRepository extends JpaRepository<Membership, MembershipId> {

  List<Membership> findByIdUserIdAndStatus(UUID userId, MembershipStatus status);

  List<Membership> findByIdOrganizationId(UUID organizationId);
}
