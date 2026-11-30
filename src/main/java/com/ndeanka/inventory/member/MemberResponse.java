package com.ndeanka.inventory.member;

import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import com.ndeanka.inventory.tenancy.entities.MembershipStatus;
import java.time.Instant;
import java.util.UUID;

public record MemberResponse(
    UUID userId, String email, MembershipRole role, MembershipStatus status, Instant joinedAt) {}
