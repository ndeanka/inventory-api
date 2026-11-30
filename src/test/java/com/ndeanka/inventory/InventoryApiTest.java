package com.ndeanka.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ndeanka.inventory.tenancy.TenantResolutionFilter;
import com.ndeanka.inventory.tenancy.entities.MembershipRole;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class InventoryApiTest extends AbstractApiTest {

  @Test
  void requestsWithoutCredentialsAreRejectedWithoutABrowserPrompt() throws Exception {
    mockMvc
        .perform(get(ITEMS))
        .andExpect(status().isUnauthorized())
        .andExpect(header().doesNotExist("WWW-Authenticate"));
  }

  @Test
  void wrongCredentialsAreRejected() throws Exception {
    mockMvc
        .perform(get(ITEMS).with(httpBasic(DEMO_USER, "wrong")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void healthIsPublic() throws Exception {
    mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
  }

  @Test
  void openApiDocumentIsPublicAndDescribesTheCatalog() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/items']").exists());
  }

  @Test
  void multipleMembershipsWithoutAnOrganizationHeaderAreRejected() throws Exception {
    newOrganization();
    newOrganization();

    mockMvc
        .perform(get(ITEMS).with(httpBasic(DEMO_USER, DEMO_PASSWORD)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("X-Organization-Id header is required"));
  }

  @Test
  void organizationHeaderThatIsNotAUuidIsRejected() throws Exception {
    mockMvc
        .perform(
            get(ITEMS)
                .with(httpBasic(DEMO_USER, DEMO_PASSWORD))
                .header(TenantResolutionFilter.ORGANIZATION_HEADER, "not-a-uuid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("X-Organization-Id must be a UUID"));
  }

  @Test
  void organizationTheUserDoesNotBelongToIsForbidden() throws Exception {
    mockMvc
        .perform(get(ITEMS).with(authAs(UUID.randomUUID())))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("You are not a member of this organization"));
  }

  @Test
  void createdItemAppearsInTheCatalog() throws Exception {
    UUID organization = newOrganization();
    create(organization, "api-1");

    mockMvc
        .perform(get(ITEMS).with(authAs(organization)).param("q", "api-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].sku").value("API-1"))
        .andExpect(jsonPath("$.items[0].version").value(0))
        .andExpect(jsonPath("$.total").value(1));
  }

  @Test
  void duplicateSkuInTheSameOrganizationReturnsConflict() throws Exception {
    UUID organization = newOrganization();
    create(organization, "dup-1");

    createItem(organization, "DUP-1").andExpect(status().isConflict());
  }

  @Test
  void sameSkuIsAllowedInDifferentOrganizations() throws Exception {
    create(newOrganization(), "SHARED-1");
    create(newOrganization(), "SHARED-1");
  }

  @Test
  void itemsAreInvisibleToOtherOrganizations() throws Exception {
    UUID owner = newOrganization();
    UUID other = newOrganization();
    String id = JsonPath.read(create(owner, "ISO-1"), "$.id");

    mockMvc
        .perform(get(ITEMS + "/{id}", id).with(authAs(other)))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(get(ITEMS).with(authAs(other)))
        .andExpect(jsonPath("$.total").value(0));
  }

  @Test
  void updateBumpsVersionAndStaleEditIsRejected() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "ver-1"), "$.id");

    mockMvc
        .perform(
            patch(ITEMS + "/{id}", id)
                .with(authAs(organization))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson("VER-1", 6, 0)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));

    mockMvc
        .perform(
            patch(ITEMS + "/{id}", id)
                .with(authAs(organization))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson("VER-1", 6, 0)))
        .andExpect(status().isConflict());

    mockMvc
        .perform(get(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
  }

  @Test
  void viewerCanReadButNotWrite() throws Exception {
    UUID organization = newOrganization(MembershipRole.VIEWER);
    String id = seedItem(organization, "VIEW-1");

    mockMvc
        .perform(get(ITEMS).with(authAs(organization)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1));
    createItem(organization, "VIEW-2")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("You do not have permission to perform this action"));
    mockMvc
        .perform(delete(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            patch(ITEMS + "/{id}", id)
                .with(authAs(organization))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson("VIEW-1", 2, 0)))
        .andExpect(status().isForbidden());
  }

  @Test
  void staffCanAdjustStockButNotEditDetailsOrCatalog() throws Exception {
    UUID organization = newOrganization(MembershipRole.STAFF);
    String id = seedItem(organization, "STAFF-1");

    mockMvc
        .perform(
            patch(ITEMS + "/{id}", id)
                .with(authAs(organization))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson("STAFF-1", 9, 0)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantityOnHand").value(9));
    mockMvc
        .perform(
            patch(ITEMS + "/{id}", id)
                .with(authAs(organization))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson("RENAMED", 9, 1)))
        .andExpect(status().isForbidden());
    createItem(organization, "STAFF-2").andExpect(status().isForbidden());
    mockMvc
        .perform(delete(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isForbidden());
  }

  @Test
  void deleteRemovesTheItem() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "del-1"), "$.id");

    mockMvc
        .perform(delete(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isNoContent());
    mockMvc
        .perform(get(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isNotFound());
  }

  @Test
  void deleteKeepsTheRowForAuditAndFreesTheSku() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "soft-1"), "$.id");

    mockMvc
        .perform(delete(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isNoContent());

    assertThat(itemsIn(organization))
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.isDeleted()).isTrue();
              assertThat(item.getDeletedBy()).isEqualTo(DEMO_USER);
              assertThat(item.getCreatedBy()).isEqualTo(DEMO_USER);
            });
    create(organization, "soft-1");
  }

  @Test
  void itemsRemainReadableWhenRedisIsDown() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "cache-1"), "$.id");

    mockMvc
        .perform(get(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sku").value("CACHE-1"));
  }

  @Test
  void unknownPathIsNotFoundNotServerError() throws Exception {
    mockMvc
        .perform(get("/api/v1/nothing").with(authAs(newOrganization())))
        .andExpect(status().isNotFound());
  }

  @Test
  void listWithGarbageParametersFallsBackToDefaults() throws Exception {
    mockMvc
        .perform(
            get(ITEMS)
                .with(authAs(newOrganization()))
                .param("stock", "bogus")
                .param("sort", "password")
                .param("page", "-4")
                .param("size", "9999"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(10))
        .andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void missingItemReturnsNotFoundWithJsonBody() throws Exception {
    mockMvc
        .perform(
            get(ITEMS + "/{id}", "00000000-0000-0000-0000-000000000000")
                .with(authAs(newOrganization())))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").exists())
        .andExpect(jsonPath("$.stackTrace").doesNotExist());
  }
}
