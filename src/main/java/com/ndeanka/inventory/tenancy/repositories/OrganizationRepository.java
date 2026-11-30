package com.ndeanka.inventory.tenancy.repositories;

import com.ndeanka.inventory.tenancy.entities.Organization;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {}
