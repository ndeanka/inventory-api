package com.ndeanka.inventory.item.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ndeanka.inventory.AbstractApiTest;
import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.method.AuthorizationAdvisor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

/** Runs against a real Redis, unlike the other API tests where Redis is unreachable. */
class ItemCacheTest extends AbstractApiTest {

  private static final int REDIS_PORT = 6379;
  private static final String CACHE_ADVISOR = "org.springframework.cache.config.internalCacheAdvisor";
  private static final String TRANSACTION_ADVISOR =
      "org.springframework.transaction.config.internalTransactionAdvisor";

  private static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7-alpine").withExposedPorts(REDIS_PORT);

  static {
    REDIS.start();
  }

  @DynamicPropertySource
  static void redisProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", REDIS::getHost);
    registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(REDIS_PORT));
  }

  @Autowired private StringRedisTemplate redis;
  @Autowired private ApplicationContext context;

  private static String cacheKey(UUID organizationId, String itemId) {
    return "inventory:items::" + organizationId + ":" + itemId;
  }

  private void read(UUID organizationId, String itemId) throws Exception {
    mockMvc
        .perform(get(ITEMS + "/{id}", itemId).with(authAs(organizationId)))
        .andExpect(status().isOk());
  }

  @Test
  void cachedItemIsNotServedToAnotherOrganization() throws Exception {
    UUID owner = newOrganization();
    UUID other = newOrganization();
    String id = JsonPath.read(create(owner, "CACHE-A"), "$.id");
    read(owner, id);

    assertThat(redis.hasKey(cacheKey(owner, id))).isTrue();
    mockMvc
        .perform(get(ITEMS + "/{id}", id).with(authAs(other)))
        .andExpect(status().isNotFound());
  }

  @Test
  void updateEvictsTheCachedItem() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "CACHE-U"), "$.id");
    read(organization, id);

    mockMvc
        .perform(
            patch(ITEMS + "/{id}", id)
                .with(authAs(organization))
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson("CACHE-U", 9, 0)))
        .andExpect(status().isOk());

    assertThat(redis.hasKey(cacheKey(organization, id))).isFalse();
    mockMvc
        .perform(get(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(jsonPath("$.quantityOnHand").value(9));
  }

  @Test
  void deleteEvictsTheCachedItem() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "CACHE-D"), "$.id");
    read(organization, id);

    mockMvc
        .perform(delete(ITEMS + "/{id}", id).with(authAs(organization)))
        .andExpect(status().isNoContent());

    assertThat(redis.hasKey(cacheKey(organization, id))).isFalse();
  }

  @Test
  void entriesExpireWithinTheConfiguredTtl() throws Exception {
    UUID organization = newOrganization();
    String id = JsonPath.read(create(organization, "CACHE-T"), "$.id");
    read(organization, id);

    Long ttlSeconds = redis.getExpire(cacheKey(organization, id), TimeUnit.SECONDS);

    assertThat(ttlSeconds).isBetween(1L, 30L);
  }

  @Test
  void methodSecurityRunsBeforeTheCacheAndTheCacheRunsBeforeTheTransaction() {
    int cacheOrder = context.getBean(CACHE_ADVISOR, Ordered.class).getOrder();
    int transactionOrder = context.getBean(TRANSACTION_ADVISOR, Ordered.class).getOrder();
    Collection<AuthorizationAdvisor> security =
        context.getBeansOfType(AuthorizationAdvisor.class).values();

    assertThat(security).isNotEmpty();
    security.forEach(advisor -> assertThat(advisor.getOrder()).isLessThan(cacheOrder));
    assertThat(cacheOrder).isLessThan(transactionOrder);
  }
}
