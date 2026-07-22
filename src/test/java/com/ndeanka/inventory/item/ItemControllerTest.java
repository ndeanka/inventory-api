package com.ndeanka.inventory.item;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.config.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class ItemControllerTest {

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
    when(items.create(any()))
        .thenReturn(
            new ItemResponse(
                id, "SKU-100", "Amoxicillin 500mg", 120, new BigDecimal("4.50"), now, now));

    mockMvc
        .perform(
            post("/api/v1/items")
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
  void getReturnsItem() throws Exception {
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-01-15T10:00:00Z");
    when(items.getById(eq(id)))
        .thenReturn(
            new ItemResponse(
                id, "SKU-100", "Amoxicillin 500mg", 120, new BigDecimal("4.50"), now, now));

    mockMvc
        .perform(get("/api/v1/items/{id}", id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Amoxicillin 500mg"));
  }

  @Test
  void duplicateSkuReturnsConflict() throws Exception {
    when(items.create(any())).thenThrow(new ConflictException("SKU already exists: SKU-DUP"));

    mockMvc
        .perform(
            post("/api/v1/items")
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
