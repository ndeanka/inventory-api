package com.ndeanka.inventory.invitation.services;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;

public record InvitationMail(
    String recipient, String organizationName, MembershipRole role, String rawToken) {}
