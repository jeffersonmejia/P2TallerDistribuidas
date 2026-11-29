package edu.restaurant.shared.presentation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class DatabaseUnavailableHttpIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private TestRestTemplate http;
    @Autowired private ObjectMapper mapper;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> postgres.getJdbcUrl() + "?connectTimeout=1&socketTimeout=2");
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.datasource.hikari.connection-timeout", () -> "2500");
    }

    @Test
    void returns503DuringPostgresInterruptionAndWorksAfterDatabaseRecovery() throws Exception {
        String containerId = postgres.getContainerId();
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(containerId).exec();
        ResponseEntity<String> unavailable;
        try {
            unavailable = http.getForEntity("/api/orders", String.class);
        } finally {
            docker.unpauseContainerCmd(containerId).exec();
        }

        assertThat(unavailable.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        JsonNode error = mapper.readTree(unavailable.getBody());
        assertThat(error.path("code").asText()).isEqualTo("DATABASE_UNAVAILABLE");
        assertThat(error.path("message").asText()).doesNotContain("jdbc", "postgres", "SQLException", "stack");
        assertThat(error.path("requestId").asText()).isNotBlank();

        ResponseEntity<String> restored = null;
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline) {
            restored = http.getForEntity("/api/orders", String.class);
            if (restored.getStatusCode().is2xxSuccessful()) break;
            Thread.sleep(100);
        }
        assertThat(restored).isNotNull();
        assertThat(restored.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
