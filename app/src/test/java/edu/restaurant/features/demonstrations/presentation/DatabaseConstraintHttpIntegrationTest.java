package edu.restaurant.features.demonstrations.presentation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
@Testcontainers(disabledWithoutDocker = true)
class DatabaseConstraintHttpIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private TestRestTemplate http;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("security.lab.operator.password", () -> "test-operator-secret");
        properties.add("security.lab.reader.password", () -> "test-reader-secret");
    }

    @Test
    void realCheckConstraintViolationReturnsSafe409AndRollsBackTheInvalidInsert() throws Exception {
        ResponseEntity<JsonNode> csrf = http.getForEntity("/api/csrf", JsonNode.class);
        String csrfToken = csrf.getBody().path("token").asText();
        String cookie = csrf.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";", 2)[0];
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("lab-operator", "test-operator-secret");
        headers.set(HttpHeaders.COOKIE, cookie);
        headers.set("X-XSRF-TOKEN", csrfToken);
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));

        ResponseEntity<String> response = http.exchange("/api/demo/laboratory/constraint-violation",
                HttpMethod.POST, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        JsonNode error = mapper.readTree(response.getBody());
        assertThat(error.path("code").asText()).isEqualTo("PERSISTENCE_CONFLICT");
        assertThat(error.path("message").asText()).doesNotContain("SQL", "constraint", "Audit_Events");
        assertThat(error.path("requestId").asText()).isNotBlank();
        assertThat(jdbc.queryForObject("select count(*) from \"Audit_Events\" where \"action\"='INVALID_LAB_ACTION'", Integer.class))
                .isZero();
    }
}
