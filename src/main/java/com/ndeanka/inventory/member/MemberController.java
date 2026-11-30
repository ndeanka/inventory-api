package com.ndeanka.inventory.member;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/members")
@Tag(name = "Members", description = "People in the organization")
public class MemberController {

  private final MemberService members;

  @GetMapping
  @Operation(summary = "List members of the organization; owners and managers only")
  public List<MemberResponse> list() {
    return members.list();
  }
}
