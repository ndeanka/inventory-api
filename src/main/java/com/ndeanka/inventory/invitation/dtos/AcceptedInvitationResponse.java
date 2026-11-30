package com.ndeanka.inventory.invitation.dtos;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.util.UUID;

public record AcceptedInvitationResponse(UUID organizationId, MembershipRole role) {}
