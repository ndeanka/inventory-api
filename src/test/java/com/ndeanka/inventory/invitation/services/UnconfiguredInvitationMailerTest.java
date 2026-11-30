package com.ndeanka.inventory.invitation.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class UnconfiguredInvitationMailerTest {

  @Test
  void refusesToDeliverSoAnInvitationIsNeverStoredWithoutAnEmail() {
    InvitationMail mail =
        new InvitationMail("someone@pharmacy.test", "Pharmacy", MembershipRole.STAFF, "token");

    assertThatThrownBy(() -> new UnconfiguredInvitationMailer().send(mail))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            ex -> assertThat(ex.getStatusCode().value()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value()));
  }
}
