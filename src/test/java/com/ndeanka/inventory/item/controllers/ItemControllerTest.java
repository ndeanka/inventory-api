package com.ndeanka.inventory.item.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.config.GlobalExceptionHandler;
import com.ndeanka.inventory.item.dtos.CatalogQuery;
import com.ndeanka.inventory.item.dtos.ItemPage;
import com.ndeanka.inventory.item.dtos.ItemResponse;
import com.ndeanka.inventory.item.dtos.UpdateItemRequest;
import com.ndeanka.inventory.item.entities.Item;
import com.ndeanka.inventory.item.services.ItemService;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class ItemControllerTest {

  private static final Principal ACTOR = () -> "tester";

  @Mock
  private ItemService items;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new ItemController(items))
        .setControllerAdvice(new GlobalExceptionHandler())
        .setMessageConverters(new JacksonJsonHttpMessageConverter())
        .build();
  }

  @Test
  void createReturnsCreated() throws Exception {
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-01-15T10:00:00Z");
    when(items.create(any(), any()))
        .thenReturn(
            new ItemResponse(
                id, "SKU-100", "Amoxicillin 500mg", 120, new BigDecimal("4.50"), 0L, now, now));

    mockMvc
        .perform(
            post("/api/v1/items").principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {
                          "sku": "SKU-100",
                          "name": "Amoxicillin 500mg",
                          "quantityOnHand": 120,
                          "unitPrice": 4.50
                        }
                        """))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "/api/v1/items/" + id))
        .andExpect(jsonPath("$.sku").value("SKU-100"));
  }

  @Test
  void listPassesCatalogQueryAndReturnsPage() throws Exception {
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-01-15T10:00:00Z");
    when(items.list(any()))
        .thenReturn(
            new ItemPage(
                List.of(
                    new ItemResponse(
                        id, "SKU-100", "Amoxicillin 500mg", 3, new BigDecimal("4.50"), 0L, now, now)),
                2,
                5,
                6));

    mockMvc
        .perform(
            get("/api/v1/items")
                .param("q", "amox")
                .param("stock", "low")
                .param("min", "1")
                .param("max", "9.5")
                .param("sort", "unitPrice")
                .param("dir", "desc")
                .param("page", "2")
                .param("size", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].sku").value("SKU-100"))
        .andExpect(jsonPath("$.page").value(2))
        .andExpect(jsonPath("$.size").value(5))
        .andExpect(jsonPath("$.total").value(6));

    ArgumentCaptor<CatalogQuery> query = ArgumentCaptor.forClass(CatalogQuery.class);
    verify(items).list(query.capture());
    assertThat(query.getValue().search()).isEqualTo("amox");
    assertThat(query.getValue().stock()).isEqualTo(CatalogQuery.StockFilter.LOW);
    assertThat(query.getValue().sort()).isEqualTo(CatalogQuery.SortColumn.UNIT_PRICE);
    assertThat(query.getValue().descending()).isTrue();
    assertThat(query.getValue().page()).isEqualTo(2);
    assertThat(query.getValue().size()).isEqualTo(5);
  }

  @Test
  void getReturnsItem() throws Exception {
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-01-15T10:00:00Z");
    when(items.getById(eq(id)))
        .thenReturn(
            new ItemResponse(
                id, "SKU-100", "Amoxicillin 500mg", 120, new BigDecimal("4.50"), 0L, now, now));

    mockMvc
        .perform(get("/api/v1/items/{id}", id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Amoxicillin 500mg"));
  }

  @Test
  void patchPassesSkuFromTheAdminForm() throws Exception {
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-01-15T10:00:00Z");
    when(items.update(eq(id), any(), any()))
        .thenReturn(
            new ItemResponse(id, "SKU-200", "Renamed", 8, new BigDecimal("4.50"), 0L, now, now));

    mockMvc
        .perform(
            patch("/api/v1/items/{id}", id)
                .principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {
                          "sku": "sku-200",
                          "name": "Renamed",
                          "quantityOnHand": 8,
                          "unitPrice": 4.50,
                          "version": 3
                        }
                        """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sku").value("SKU-200"));

    ArgumentCaptor<UpdateItemRequest> request = ArgumentCaptor.forClass(UpdateItemRequest.class);
    verify(items).update(eq(id), request.capture(), eq("tester"));
    assertThat(request.getValue().sku()).isEqualTo("sku-200");
    assertThat(request.getValue().version()).isEqualTo(3L);
  }

  @Test
  void updateWithoutVersionIsRejected() throws Exception {
    mockMvc
        .perform(
            patch("/api/v1/items/{id}", UUID.randomUUID())
                .principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {"sku": "SKU-1", "name": "N", "quantityOnHand": 1, "unitPrice": 1.00}
                        """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void missingQuantityIsRejected() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/items").principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"sku": "SKU-1", "name": "N", "unitPrice": 1.00}
                    """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void priceWithTooManyDecimalsIsRejected() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/items").principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {"sku": "SKU-1", "name": "N", "quantityOnHand": 1, "unitPrice": 1.005}
                        """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void malformedJsonReturnsBadRequest() throws Exception {
    mockMvc
        .perform(post("/api/v1/items").principal(ACTOR).contentType(MediaType.APPLICATION_JSON).content("{oops"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void invalidIdReturnsBadRequest() throws Exception {
    mockMvc.perform(get("/api/v1/items/{id}", "not-a-uuid")).andExpect(status().isBadRequest());
  }

  @Test
  void unsupportedMethodReturnsMethodNotAllowed() throws Exception {
    mockMvc.perform(put("/api/v1/items/{id}", UUID.randomUUID()))
        .andExpect(status().isMethodNotAllowed());
  }

  @Test
  void unsupportedMediaTypeIsNotReportedAsServerError() throws Exception {
    mockMvc
        .perform(post("/api/v1/items").principal(ACTOR).contentType(MediaType.TEXT_PLAIN).content("x"))
        .andExpect(status().isUnsupportedMediaType());
  }

  @Test
  void unexpectedFailureReturnsGenericServerError() throws Exception {
    when(items.getById(any())).thenThrow(new IllegalStateException("secret internals"));

    mockMvc
        .perform(get("/api/v1/items/{id}", UUID.randomUUID()))
        .andExpect(status().isInternalServerError())
        .andExpect(content().string(not(containsString("secret internals"))));
  }

  @Test
  void optimisticLockFailureReturnsConflict() throws Exception {
    when(items.update(any(), any(), any()))
        .thenThrow(new ObjectOptimisticLockingFailureException(Item.class, "id"));

    mockMvc
        .perform(
            patch("/api/v1/items/{id}", UUID.randomUUID())
                .principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {"sku": "S", "name": "N", "quantityOnHand": 1, "unitPrice": 1.00, "version": 0}
                        """))
        .andExpect(status().isConflict());
  }

  @Test
  void duplicateSkuReturnsConflict() throws Exception {
    when(items.create(any(), any())).thenThrow(new ConflictException("SKU already exists: SKU-DUP"));

    mockMvc
        .perform(
            post("/api/v1/items").principal(ACTOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {
                          "sku": "SKU-DUP",
                          "name": "Ibuprofen",
                          "quantityOnHand": 10,
                          "unitPrice": 1.25
                        }
                        """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("SKU already exists: SKU-DUP"));
  }
}
