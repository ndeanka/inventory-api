package com.ndeanka.inventory;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import com.ndeanka.inventory.tenancy.TenantContext;
import com.ndeanka.inventory.tenancy.TenantContextHolder;
import com.ndeanka.inventory.tenancy.TenantResolutionFilter;
import com.ndeanka.inventory.tenancy.entities.Membership;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import com.ndeanka.inventory.tenancy.entities.Organization;
import com.ndeanka.inventory.tenancy.repositories.AppUserRepository;
import com.ndeanka.inventory.tenancy.repositories.MembershipRepository;
import com.ndeanka.inventory.tenancy.repositories.OrganizationRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Full-stack API tests where every test works in its own organization. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractApiTest extends AbstractPostgresIT {

  protected static final String DEMO_USER = "demo";
  protected static final String DEMO_PASSWORD = "demo";
  protected static final String ITEMS = "/api/v1/items";

  @Autowired protected MockMvc mockMvc;
  @Autowired private ItemRepository repository;
  @Autowired private OrganizationRepository organizations;
  @Autowired private MembershipRepository memberships;
  @Autowired private AppUserRepository users;
  @Autowired private TenantContextHolder tenants;

  private UUID demoUserId;

  @BeforeEach
  void loadDemoUser() {
    demoUserId = users.findByIdpSubject(DEMO_USER).orElseThrow().getId();
  }

  /** The demo user becomes a member of a new organization with the given role. */
  protected UUID newOrganization(MembershipRole role) {
    Organization organization = organizations.save(new Organization("Pharmacy " + UUID.randomUUID()));
    memberships.save(new Membership(organization.getId(), demoUserId, role));
    return organization.getId();
  }

  protected UUID newOrganization() {
    return newOrganization(MembershipRole.OWNER);
  }

  protected static RequestPostProcessor authAs(UUID organizationId) {
    RequestPostProcessor basic = httpBasic(DEMO_USER, DEMO_PASSWORD);
    return request -> {
      basic.postProcessRequest(request);
      request.addHeader(TenantResolutionFilter.ORGANIZATION_HEADER, organizationId.toString());
      return request;
    };
  }

  protected static String createJson(String sku) {
    return """
        {"sku": "%s", "name": "Item", "quantityOnHand": 5, "unitPrice": 2.50}
        """.formatted(sku);
  }

  protected static String updateJson(String sku, int quantity, long version) {
    return """
        {"sku": "%s", "name": "Item", "quantityOnHand": %d, "unitPrice": 2.50, "version": %d}
        """.formatted(sku, quantity, version);
  }

  protected ResultActions createItem(UUID organizationId, String sku) throws Exception {
    return mockMvc.perform(
        post(ITEMS)
            .with(authAs(organizationId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(createJson(sku)));
  }

  protected String create(UUID organizationId, String sku) throws Exception {
    return createItem(organizationId, sku)
        .andExpect(status().isCreated())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  /** Inserts an item directly, bypassing the API and its permission checks. */
  protected String seedItem(UUID organizationId, String sku) {
    tenants.set(new TenantContext(organizationId, demoUserId, MembershipRole.OWNER));
    try {
      Item item =
          repository.saveAndFlush(
              Item.create(organizationId, sku, "Item", 1, new BigDecimal("2.50"), DEMO_USER));
      return item.getId().toString();
    } finally {
      tenants.clear();
    }
  }

  protected List<Item> itemsIn(UUID organizationId) {
    tenants.set(new TenantContext(organizationId, demoUserId, MembershipRole.OWNER));
    try {
      return repository.findAll();
    } finally {
      tenants.clear();
    }
  }
}
