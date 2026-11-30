package com.ndeanka.inventory.member;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ndeanka.inventory.AbstractApiTest;
import com.ndeanka.inventory.tenancy.entities.AppUser;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class MemberApiTest extends AbstractApiTest {

  private static final String MEMBERS = "/api/v1/members";

  @Autowired private AppUserRepository users;
  @Autowired private MembershipRepository memberships;

  @Test
  void ownerSeesEveryMemberOfTheOrganization() throws Exception {
    UUID organization = newOrganization();
    AppUser colleague = users.save(new AppUser("sub-colleague-" + UUID.randomUUID(), "colleague@pharmacy.test"));
    memberships.save(new Membership(organization, colleague.getId(), MembershipRole.STAFF));

    mockMvc
        .perform(get(MEMBERS).with(authAs(organization)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(2)))
        .andExpect(jsonPath("$[*].email", hasItem("colleague@pharmacy.test")))
        .andExpect(jsonPath("$[*].role", hasItem("STAFF")));
  }

  @Test
  void managerCanListMembers() throws Exception {
    UUID organization = newOrganization(MembershipRole.MANAGER);

    mockMvc.perform(get(MEMBERS).with(authAs(organization))).andExpect(status().isOk());
  }

  @Test
  void staffCannotListMembers() throws Exception {
    UUID organization = newOrganization(MembershipRole.STAFF);

    mockMvc.perform(get(MEMBERS).with(authAs(organization))).andExpect(status().isForbidden());
  }
}
