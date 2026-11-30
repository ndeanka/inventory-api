package com.ndeanka.inventory.invitation.services;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ndeanka.inventory.config.EmailProperties;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class PostmarkInvitationMailerTest {

  private static final InvitationMail MAIL =
      new InvitationMail("new@pharmacy.test", "Pharmacy", MembershipRole.STAFF, "raw-token");
  private static final String SEND_URL = PostmarkInvitationMailer.BASE_URL + "/email";

  @Test
  void sendsTheAcceptLinkThroughPostmarkWithTheServerToken() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("X-Postmark-Server-Token", "server-token"))
        .andExpect(jsonPath("$.To").value("new@pharmacy.test"))
        .andExpect(jsonPath("$.MessageStream").value("outbound"))
        .andExpect(
            jsonPath(
                "$.TextBody",
                containsString("https://admin.example/accept-invitation?token=raw-token")))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

    new PostmarkInvitationMailer(builder, configured("server-token")).send(MAIL);

    server.verify();
  }

  @Test
  void refusesToSendWithoutAServerTokenSoNothingIsStoredUnsent() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    assertThatThrownBy(() -> new PostmarkInvitationMailer(builder, configured("")).send(MAIL))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            ex -> assertUnavailable(ex));

    server.verify();
  }

  @Test
  void reportsAPostmarkFailureAsUnavailableSoTheInvitationIsRolledBack() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server.expect(requestTo(SEND_URL)).andRespond(withServerError());

    assertThatThrownBy(() -> new PostmarkInvitationMailer(builder, configured("server-token")).send(MAIL))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            ex -> assertUnavailable(ex));
  }

  private static void assertUnavailable(ResponseStatusException ex) {
    org.assertj.core.api.Assertions.assertThat(ex.getStatusCode().value())
        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
  }

  private static EmailProperties configured(String serverToken) {
    return new EmailProperties(
        "noreply@inventory.example", serverToken, "https://admin.example/accept-invitation");
  }
}
