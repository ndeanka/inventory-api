package com.ndeanka.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ndeanka.inventory.item.repositories.ItemRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
class InventoryApiTest {

  private static final RequestPostProcessor AUTH = httpBasic("test", "test");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ItemRepository repository;

  @AfterEach
  void clean() {
    repository.deleteAll();
  }

  private String create(String sku) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/items")
                .with(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(sku, 1)))
        .andExpect(status().isCreated())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private static String body(String sku, long version) {
    return """
        {"sku": "%s", "name": "Item", "quantityOnHand": 5, "unitPrice": 2.50, "version": %d}
        """.formatted(sku, version);
  }

  @Test
  void requestsWithoutCredentialsAreRejectedWithoutABrowserPrompt() throws Exception {
    mockMvc
        .perform(get("/api/v1/items"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().doesNotExist("WWW-Authenticate"));
  }

  @Test
  void wrongCredentialsAreRejected() throws Exception {
    mockMvc
        .perform(get("/api/v1/items").with(httpBasic("test", "wrong")))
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
  void createdItemAppearsInTheCatalog() throws Exception {
    create("api-1");

    mockMvc
        .perform(get("/api/v1/items").with(AUTH).param("q", "api-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].sku").value("API-1"))
        .andExpect(jsonPath("$.items[0].version").value(0))
        .andExpect(jsonPath("$.total").value(1));
  }

  @Test
  void duplicateSkuReturnsConflict() throws Exception {
    create("dup-1");

    mockMvc
        .perform(
            post("/api/v1/items")
                .with(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("DUP-1", 0)))
        .andExpect(status().isConflict());
  }

  @Test
  void updateBumpsVersionAndStaleEditIsRejected() throws Exception {
    String created = create("ver-1");
    String id = JsonPath.read(created, "$.id");

    mockMvc
        .perform(
            patch("/api/v1/items/{id}", id)
                .with(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("VER-1", 0).replace("\"quantityOnHand\": 5", "\"quantityOnHand\": 6")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));

    mockMvc
        .perform(
            patch("/api/v1/items/{id}", id)
                .with(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("VER-1", 0)))
        .andExpect(status().isConflict());

    mockMvc
        .perform(get("/api/v1/items/{id}", id).with(AUTH))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
  }

  @Test
  void deleteRemovesTheItem() throws Exception {
    String id = JsonPath.read(create("del-1"), "$.id");

    mockMvc.perform(delete("/api/v1/items/{id}", id).with(AUTH)).andExpect(status().isNoContent());
    mockMvc.perform(get("/api/v1/items/{id}", id).with(AUTH)).andExpect(status().isNotFound());
  }

  @Test
  void deleteKeepsTheRowForAuditAndFreesTheSku() throws Exception {
    String id = JsonPath.read(create("soft-1"), "$.id");

    mockMvc.perform(delete("/api/v1/items/{id}", id).with(AUTH)).andExpect(status().isNoContent());

    assertThat(repository.findAll())
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.isDeleted()).isTrue();
              assertThat(item.getDeletedBy()).isEqualTo("test");
              assertThat(item.getCreatedBy()).isEqualTo("test");
            });
    create("soft-1");
  }

  @Test
  void itemsRemainReadableWhenRedisIsDown() throws Exception {
    String id = JsonPath.read(create("cache-1"), "$.id");

    mockMvc
        .perform(get("/api/v1/items/{id}", id).with(AUTH))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sku").value("CACHE-1"));
  }

  @Test
  void unknownPathIsNotFoundNotServerError() throws Exception {
    mockMvc.perform(get("/api/v1/nothing").with(AUTH)).andExpect(status().isNotFound());
  }

  @Test
  void listWithGarbageParametersFallsBackToDefaults() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/items")
                .with(AUTH)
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
        .perform(get("/api/v1/items/{id}", "00000000-0000-0000-0000-000000000000").with(AUTH))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").exists())
        .andExpect(jsonPath("$.stackTrace").doesNotExist());
  }
}
