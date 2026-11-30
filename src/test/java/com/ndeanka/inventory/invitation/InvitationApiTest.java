package com.ndeanka.inventory.invitation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ndeanka.inventory.AbstractApiTest;
import com.ndeanka.inventory.invitation.services.InvitationMail;
import com.ndeanka.inventory.invitation.services.InvitationMailer;
import com.ndeanka.inventory.tenancy.TenantResolutionFilter;
import com.ndeanka.inventory.tenancy.entities.AppUser;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

@Import(InvitationApiTest.RecordingMailerConfig.class)
class InvitationApiTest extends AbstractApiTest {

  private static final String INVITATIONS = "/api/v1/invitations";
  private static final String ACCEPT = TenantResolutionFilter.ACCEPT_INVITATION_PATH;
  private static final String ORGANIZATION = TenantResolutionFilter.ORGANIZATION_HEADER;

  @Autowired private RecordingMailer mailer;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AppUserRepository users;
  @Autowired private MembershipRepository memberships;

  @BeforeEach
  void clearMail() {
    mailer.sent.clear();
  }

  @Test
  void ownerInvitesStaffAndTheTokenIsEmailedNotReturned() throws Exception {
    UUID organization = newOrganization();

    invite(organization, "new.staff@pharmacy.test", "STAFF")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.token").doesNotExist());

    InvitationMail mail = mailer.last();
    assertThat(mail.recipient()).isEqualTo("new.staff@pharmacy.test");
    assertThat(mail.role()).isEqualTo(MembershipRole.STAFF);
    assertThat(mail.rawToken()).isNotBlank();
  }

  @Test
  void managerInvitesStaffButNotOwners() throws Exception {
    UUID organization = newOrganization(MembershipRole.MANAGER);

    invite(organization, "staff@pharmacy.test", "STAFF").andExpect(status().isCreated());
    invite(organization, "owner@pharmacy.test", "OWNER").andExpect(status().isForbidden());
  }

  @Test
  void staffCannotInvite() throws Exception {
    UUID organization = newOrganization(MembershipRole.STAFF);

    invite(organization, "someone@pharmacy.test", "VIEWER").andExpect(status().isForbidden());
  }

  @Test
  void invitingAgainRevokesTheEarlierLinkAndKeepsOnePendingInvitation() throws Exception {
    UUID organization = newOrganization();
    invite(organization, "twice@pharmacy.test", "STAFF").andExpect(status().isCreated());
    String firstToken = mailer.last().rawToken();
    invite(organization, "twice@pharmacy.test", "STAFF").andExpect(status().isCreated());

    mockMvc
        .perform(get(INVITATIONS).with(authAs(organization)))
        .andExpect(jsonPath("$", hasSize(1)));
    accept(firstToken, "sub-twice", "twice@pharmacy.test", true).andExpect(status().isNotFound());
  }

  @Test
  void acceptingJoinsTheOrganizationWithTheInvitedRole() throws Exception {
    UUID organization = newOrganization();
    invite(organization, "joiner@pharmacy.test", "PHARMACIST").andExpect(status().isCreated());

    accept(mailer.last().rawToken(), "sub-joiner", "Joiner@Pharmacy.test", true)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.organizationId").value(organization.toString()))
        .andExpect(jsonPath("$.role").value("PHARMACIST"));

    mockMvc
        .perform(
            get("/api/v1/items")
                .with(jwt().jwt(builder -> builder.subject("sub-joiner")))
                .header(ORGANIZATION, organization.toString()))
        .andExpect(status().isOk());
  }

  @Test
  void acceptingWithAnotherEmailIsForbidden() throws Exception {
    UUID organization = newOrganization();
    invite(organization, "intended@pharmacy.test", "STAFF").andExpect(status().isCreated());

    accept(mailer.last().rawToken(), "sub-other", "someone.else@pharmacy.test", true)
        .andExpect(status().isForbidden());
  }

  @Test
  void acceptingWithAnUnverifiedEmailIsForbidden() throws Exception {
    UUID organization = newOrganization();
    invite(organization, "unverified@pharmacy.test", "STAFF").andExpect(status().isCreated());

    accept(mailer.last().rawToken(), "sub-unverified", "unverified@pharmacy.test", false)
        .andExpect(status().isForbidden());
  }

  @Test
  void anInvitationCanBeAcceptedOnlyOnce() throws Exception {
    UUID organization = newOrganization();
    invite(organization, "once@pharmacy.test", "STAFF").andExpect(status().isCreated());
    String token = mailer.last().rawToken();
    accept(token, "sub-once", "once@pharmacy.test", true).andExpect(status().isOk());

    accept(token, "sub-once-again", "once@pharmacy.test", true)
        .andExpect(status().isNotFound());
  }

  @Test
  void expiredInvitationIsRejected() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(invite(organization, "late@pharmacy.test", "STAFF")
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    jdbc.update("update invitations set expires_at = now() - interval '1 day' where id = cast(? as uuid)", id);

    accept(mailer.last().rawToken(), "sub-late", "late@pharmacy.test", true)
        .andExpect(status().isNotFound());
  }

  @Test
  void revokedInvitationCannotBeAccepted() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(invite(organization, "revoked@pharmacy.test", "STAFF")
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    mockMvc
        .perform(delete(INVITATIONS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isNoContent());

    accept(mailer.last().rawToken(), "sub-revoked", "revoked@pharmacy.test", true)
        .andExpect(status().isNotFound());
  }

  @Test
  void revokingAnotherOrganizationsInvitationIsNotFound() throws Exception {
    UUID owned = newOrganization();
    UUID other = newOrganization();
    String id = JsonPath.read(invite(owned, "mine@pharmacy.test", "STAFF")
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

    mockMvc
        .perform(delete(INVITATIONS + "/{id}", id).with(authAs(other)))
        .andExpect(status().isNotFound());
  }

  @Test
  void acceptingWhenAlreadyAMemberIsAConflict() throws Exception {
    UUID organization = newOrganization();
    AppUser existing = users.save(new AppUser("sub-existing", "existing@pharmacy.test"));
    memberships.save(new Membership(organization, existing.getId(), MembershipRole.STAFF));
    invite(organization, "existing@pharmacy.test", "STAFF").andExpect(status().isCreated());

    accept(mailer.last().rawToken(), "sub-existing", "existing@pharmacy.test", true)
        .andExpect(status().isConflict());
  }

  @Test
  void failedDeliveryReturnsTheReasonAndStoresNothing() throws Exception {
    UUID organization = newOrganization();
    mailer.failNextDelivery = true;

    invite(organization, "undelivered@pharmacy.test", "STAFF")
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.message").value("Invitation email is not configured"));

    mockMvc
        .perform(get(INVITATIONS).with(authAs(organization)))
        .andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void pendingListHidesRevokedInvitations() throws Exception {
    UUID organization = newOrganization();
    String revokedId = JsonPath.read(invite(organization, "gone@pharmacy.test", "STAFF")
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    invite(organization, "kept@pharmacy.test", "VIEWER").andExpect(status().isCreated());
    mockMvc
        .perform(delete(INVITATIONS + "/{id}", revokedId).with(authAs(organization)))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(get(INVITATIONS).with(authAs(organization)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].email").value("kept@pharmacy.test"));
  }

  private ResultActions invite(UUID organization, String email, String role) throws Exception {
    return mockMvc.perform(
        post(INVITATIONS)
            .with(authAs(organization))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"email": "%s", "role": "%s"}
                """.formatted(email, role)));
  }

  private ResultActions accept(String token, String subject, String email, boolean verified)
      throws Exception {
    return mockMvc.perform(
        post(ACCEPT)
            .with(
                jwt()
                    .jwt(
                        builder ->
                            builder
                                .subject(subject)
                                .claim("email", email)
                                .claim("email_verified", verified)))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"token": "%s"}
                """.formatted(token)));
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class RecordingMailerConfig {

    @Bean
    @Primary
    RecordingMailer recordingMailer() {
      return new RecordingMailer();
    }
  }

  static class RecordingMailer implements InvitationMailer {

    final List<InvitationMail> sent = new CopyOnWriteArrayList<>();
    volatile boolean failNextDelivery;

    @Override
    public void send(InvitationMail mail) {
      if (failNextDelivery) {
        failNextDelivery = false;
        throw new ResponseStatusException(
            HttpStatus.SERVICE_UNAVAILABLE, "Invitation email is not configured");
      }
      sent.add(mail);
    }

    InvitationMail last() {
      return sent.getLast();
    }
  }
}
