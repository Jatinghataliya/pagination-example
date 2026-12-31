package com.example.pagination;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class ProductPaginationIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.sql.init.mode", () -> "always");
        registry.add("pagination.cursor.secret", () -> "integration-test-secret-key-at-least-32-bytes");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM products");
        Instant createdAt = Instant.parse("2025-01-01T00:00:00Z");
        List.of("A", "B", "C", "D", "E")
                .forEach(name -> insertProduct(name, "electronics", "10.0000", createdAt));
    }

    @Test
    void stableTieBreakerAndBidirectionalCursorRoundTrip() throws Exception {
        JsonNode first = getJson("/api/v1/products/cursor?sort=price,asc&limit=2");
        String firstIds = ids(first);
        assertThat(first.path("pagination").path("hasPrev").asBoolean()).isFalse();
        assertThat(first.path("pagination").path("hasNext").asBoolean()).isTrue();

        String nextCursor = first.path("pagination").path("nextCursor").asText();
        JsonNode second = getJson("/api/v1/products/cursor?sort=price,asc&limit=2&cursor=" + nextCursor);
        assertThat(second.path("pagination").path("hasPrev").asBoolean()).isTrue();
        assertThat(itemIds(second)).doesNotContainAnyElementsOf(itemIds(first));

        String prevCursor = second.path("pagination").path("prevCursor").asText();
        JsonNode returned = getJson("/api/v1/products/cursor?sort=price,asc&limit=2&cursor=" + prevCursor);
        assertThat(ids(returned)).isEqualTo(firstIds);
        assertThat(returned.path("pagination").path("hasPrev").asBoolean()).isFalse();
    }

    @Test
    void deletedCursorAnchorDoesNotBlockForwardTraversal() throws Exception {
        JsonNode first = getJson("/api/v1/products/cursor?sort=price,asc&limit=2");
        UUID anchorId = UUID.fromString(first.path("data").get(1).path("id").asText());
        jdbcTemplate.update("UPDATE products SET deleted_at = ? WHERE id = ?",
                Timestamp.from(Instant.now()), anchorId);

        JsonNode second = getJson("/api/v1/products/cursor?sort=price,asc&limit=2&cursor="
                + first.path("pagination").path("nextCursor").asText());
        assertThat(second.path("data").size()).isEqualTo(2);
        assertThat(ids(second)).doesNotContain(anchorId.toString());
    }

    @Test
    void rejectsTamperedAndFilterMismatchedCursors() throws Exception {
        JsonNode first = getJson("/api/v1/products/cursor?sort=price,asc&limit=2");
        String cursor = first.path("pagination").path("nextCursor").asText();
        mockMvc.perform(get("/api/v1/products/cursor")
                        .queryParam("sort", "price,asc")
                        .queryParam("limit", "2")
                        .queryParam("category", "other")
                        .queryParam("cursor", cursor))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/products/cursor")
                        .queryParam("cursor", cursor + "x"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void offsetAndKeysetEndpointsReturnDeterministicSlices() throws Exception {
        JsonNode offset = getJson("/api/v1/products/offset?sort=price,asc&offset=0&limit=2");
        assertThat(offset.path("pagination").path("totalItems").asLong()).isEqualTo(5);
        assertThat(offset.path("pagination").path("hasNext").asBoolean()).isTrue();

        JsonNode first = getJson("/api/v1/products/keyset?sort=price,asc&limit=2");
        String anchorId = first.path("data").get(1).path("id").asText();
        JsonNode second = getJson("/api/v1/products/keyset?sort=price,asc&limit=2&afterId="
                + anchorId + "&afterSortValue=10.0000");
        assertThat(second.path("data").size()).isEqualTo(2);
        assertThat(second.path("data").get(0).path("id").asText()).isNotEqualTo(anchorId);
    }

    private void insertProduct(String name, String category, String price, Instant createdAt) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        jdbcTemplate.update("""
                INSERT INTO products (id, name, category, price, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, name, category, new BigDecimal(price), "ACTIVE", Timestamp.from(createdAt));
    }

    private JsonNode getJson(String uri) throws Exception {
        String body = mockMvc.perform(get(uri).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private String ids(JsonNode response) {
        return String.join(",", itemIds(response));
    }

    private List<String> itemIds(JsonNode response) {
        List<String> values = new java.util.ArrayList<>();
        response.path("data").forEach(item -> values.add(item.path("id").asText()));
        return values;
    }
}
