package com.ndeanka.inventory.tenancy.repositories;

import com.ndeanka.inventory.tenancy.entities.AppUser;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

  Optional<AppUser> findByIdpSubject(String idpSubject);
}
