package com.ndeanka.inventory.invitation.services;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ndeanka.inventory.config.EmailProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sends invitation links through Postmark. Without a server token it refuses to send, so no
 * invitation is stored that nobody receives.
 */
@Component
class PostmarkInvitationMailer implements InvitationMailer {

  static final String BASE_URL = "https://api.postmarkapp.com";

  private static final Logger log = LoggerFactory.getLogger(PostmarkInvitationMailer.class);
  private static final String TOKEN_HEADER = "X-Postmark-Server-Token";
  private static final String NOT_CONFIGURED = "Invitation email is not configured";
  private static final String DELIVERY_FAILED =
      "The invitation email could not be sent. Nothing was saved; try again.";

  private final RestClient postmark;
  private final EmailProperties email;

  PostmarkInvitationMailer(RestClient.Builder builder, EmailProperties email) {
    this.postmark = builder.baseUrl(BASE_URL).build();
    this.email = email;
  }

  @Override
  public void send(InvitationMail mail) {
    if (isBlank(email.postmarkServerToken())) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, NOT_CONFIGURED);
    }
    try {
      postmark
          .post()
          .uri("/email")
          .header(TOKEN_HEADER, email.postmarkServerToken())
          .contentType(MediaType.APPLICATION_JSON)
          .body(message(mail))
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientException ex) {
      log.warn("Postmark did not accept an invitation email: {}", ex.getMessage());
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, DELIVERY_FAILED, ex);
    }
  }

  private PostmarkMessage message(InvitationMail mail) {
    String link = email.invitationAcceptUrl() + "?token=" + mail.rawToken();
    String organization = mail.organizationName();
    return new PostmarkMessage(
        email.from(),
        mail.recipient(),
        "Invitation to join " + organization,
        "You have been invited to join " + organization + " as " + mail.role() + ".\n\n"
            + "Accept within 7 days: " + link + "\n\n"
            + "If you did not expect this invitation, ignore this email.",
        "outbound");
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  private record PostmarkMessage(
      @JsonProperty("From") String from,
      @JsonProperty("To") String to,
      @JsonProperty("Subject") String subject,
      @JsonProperty("TextBody") String textBody,
      @JsonProperty("MessageStream") String messageStream) {}
}
