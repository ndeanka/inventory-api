package com.ndeanka.inventory.me;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ndeanka.inventory.AbstractApiTest;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class MeApiTest extends AbstractApiTest {

  private static final String ME = "/api/v1/me";

  @Autowired private JdbcTemplate jdbc;

  @Test
  void listsOnlyActiveOrganizationsWithTheRoleInEach() throws Exception {
    var active = newOrganization(MembershipRole.MANAGER);
    var suspended = newOrganization(MembershipRole.STAFF);
    jdbc.update("update organizations set status = 'SUSPENDED' where id = cast(? as uuid)", suspended.toString());

    mockMvc
        .perform(get(ME).with(signedIn()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organizations", hasSize(1)))
        .andExpect(jsonPath("$.organizations[0].id").value(active.toString()))
        .andExpect(jsonPath("$.organizations[0].role").value("MANAGER"));
  }

  @Test
  void userWithoutAnyInvitationGetsAnEmptyListWithoutAnOrganizationHeader() throws Exception {
    mockMvc
        .perform(get(ME).with(jwt().jwt(builder -> builder.subject("stranger-" + System.nanoTime()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organizations", hasSize(0)));
  }
}
