package com.ndeanka.inventory.me;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/me")
@Tag(name = "Me", description = "The signed-in user's organizations")
public class MeController {

  private final MeService me;

  @GetMapping
  @Operation(summary = "Organizations the signed-in user belongs to; empty until an invitation is accepted")
  public MeResponse current(@AuthenticationPrincipal Jwt identity) {
    return me.current(identity.getSubject());
  }
}
