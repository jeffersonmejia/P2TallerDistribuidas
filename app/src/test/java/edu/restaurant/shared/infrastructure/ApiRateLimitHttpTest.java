package edu.restaurant.shared.infrastructure;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.restaurant.shared.presentation.HealthController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = HealthController.class)
@Import({DemoSecurityConfiguration.class, CorrelationIdFilter.class, ApiRateLimitFilter.class})
@TestPropertySource(properties = {"api.rate-limit.max-requests=2", "api.rate-limit.window-seconds=60"})
class ApiRateLimitHttpTest {
    @Autowired private MockMvc mvc;

    @Test
    void returns429AfterTheConfiguredNumberOfHttpRequests() throws Exception {
        mvc.perform(get("/api/missing-one")).andExpect(status().isNotFound());
        mvc.perform(get("/api/missing-two")).andExpect(status().isNotFound());

        mvc.perform(get("/api/missing-three"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.requestId").exists());
    }
}
