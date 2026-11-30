package com.ndeanka.inventory.tenancy;

import com.ndeanka.inventory.common.ApiError;
import com.ndeanka.inventory.tenancy.entities.AppUser;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.MembershipStatus;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Binds the caller's organization for each API request. The organization comes from
 * {@code X-Organization-Id}, or from the user's only membership when the header is absent.
 * Runs after authentication, so anonymous requests still receive 401.
 */
public class TenantResolutionFilter extends OncePerRequestFilter {

  public static final String ORGANIZATION_HEADER = "X-Organization-Id";

  public static final String ACCEPT_INVITATION_PATH = "/api/v1/invitations/accept";
  public static final String ME_PATH = "/api/v1/me";

  private static final String API_PREFIX = "/api/";
  private static final Set<String> TENANT_FREE_PATHS = Set.of(ACCEPT_INVITATION_PATH, ME_PATH);
  private static final String NOT_A_MEMBER = "You are not a member of this organization";
  private static final String HEADER_REQUIRED = "X-Organization-Id header is required";
  private static final String HEADER_NOT_UUID = "X-Organization-Id must be a UUID";

  private final AppUserRepository users;
  private final MembershipRepository memberships;
  private final TenantContextHolder tenants;
  private final JsonMapper mapper;

  public TenantResolutionFilter(
      AppUserRepository users,
      MembershipRepository memberships,
      TenantContextHolder tenants,
      JsonMapper mapper) {
    this.users = users;
    this.memberships = memberships;
    this.tenants = tenants;
    this.mapper = mapper;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI();
    return !path.startsWith(API_PREFIX) || TENANT_FREE_PATHS.contains(path) || !isAuthenticated();
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    TenantContext tenant;
    try {
      tenant = resolve(request.getHeader(ORGANIZATION_HEADER), currentUsername());
    } catch (TenantRejectedException rejected) {
      reject(request, response, rejected);
      return;
    }
    tenants.set(tenant);
    try {
      chain.doFilter(request, response);
    } finally {
      tenants.clear();
    }
  }

  private TenantContext resolve(String organizationHeader, String subject) {
    AppUser user =
        users
            .findByIdpSubject(subject)
            .orElseThrow(() -> new TenantRejectedException(HttpStatus.FORBIDDEN, NOT_A_MEMBER));
    List<Membership> active =
        memberships.findByIdUserIdAndStatus(user.getId(), MembershipStatus.ACTIVE);
    Membership chosen =
        isBlank(organizationHeader)
            ? soleMembership(active)
            : requestedMembership(active, organizationHeader);
    return new TenantContext(chosen.getId().getOrganizationId(), user.getId(), chosen.getRole());
  }

  private static Membership soleMembership(List<Membership> active) {
    if (active.isEmpty()) {
      throw new TenantRejectedException(HttpStatus.FORBIDDEN, NOT_A_MEMBER);
    }
    if (active.size() > 1) {
      throw new TenantRejectedException(HttpStatus.BAD_REQUEST, HEADER_REQUIRED);
    }
    return active.get(0);
  }

  private static Membership requestedMembership(List<Membership> active, String header) {
    UUID organizationId = parseOrganizationId(header);
    return active.stream()
        .filter(membership -> membership.getId().getOrganizationId().equals(organizationId))
        .findFirst()
        .orElseThrow(() -> new TenantRejectedException(HttpStatus.FORBIDDEN, NOT_A_MEMBER));
  }

  private static UUID parseOrganizationId(String header) {
    try {
      return UUID.fromString(header.trim());
    } catch (IllegalArgumentException ex) {
      throw new TenantRejectedException(HttpStatus.BAD_REQUEST, HEADER_NOT_UUID);
    }
  }

  private void reject(
      HttpServletRequest request, HttpServletResponse response, TenantRejectedException rejected)
      throws IOException {
    HttpStatus status = rejected.status;
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    mapper.writeValue(
        response.getOutputStream(),
        new ApiError(
            Instant.now(),
            status.value(),
            status.getReasonPhrase(),
            rejected.getMessage(),
            request.getRequestURI(),
            List.of()));
  }

  private static String currentUsername() {
    return SecurityContextHolder.getContext().getAuthentication().getName();
  }

  private static boolean isAuthenticated() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
        && authentication.isAuthenticated()
        && !(authentication instanceof AnonymousAuthenticationToken);
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  private static final class TenantRejectedException extends RuntimeException {

    private final HttpStatus status;

    TenantRejectedException(HttpStatus status, String message) {
      super(message);
      this.status = status;
    }
  }
}
