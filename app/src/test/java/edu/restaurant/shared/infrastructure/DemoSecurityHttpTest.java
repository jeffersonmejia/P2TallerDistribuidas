package edu.restaurant.shared.infrastructure;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.restaurant.features.demonstrations.application.DemonstrationApplicationService;
import edu.restaurant.features.demonstrations.application.DemoPersistenceProbePort;
import edu.restaurant.features.orders.domain.OrderException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = edu.restaurant.features.demonstrations.presentation.DemonstrationController.class)
@Import({DemoSecurityConfiguration.class, CorrelationIdFilter.class})
@ActiveProfiles("demo")
@TestPropertySource(properties = {
        "security.lab.reader.username=reader",
        "security.lab.reader.password=reader-secret",
        "security.lab.operator.username=operator",
        "security.lab.operator.password=operator-secret"
})
class DemoSecurityHttpTest {
    @Autowired private MockMvc mvc;
    @MockBean private DemonstrationApplicationService service;
    @MockBean private DemoPersistenceProbePort persistenceProbe;

    @Test
    void missingCredentialsReturnUniform401Response() throws Exception {
        mvc.perform(get("/api/demo/laboratory/scenarios").with(request -> {
                    request.setRemoteAddr("127.0.0.1");
                    return request;
                }))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.requestId").exists())
                .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.containsString("Basic")));
        mvc.perform(get("/api/demo/laboratory/scenarios").with(httpBasic("reader", "wrong-secret")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void viewerCanReadScenariosButCannotExecuteOne() throws Exception {
        when(service.scenarios()).thenReturn(List.of());
        mvc.perform(get("/api/demo/laboratory/scenarios").with(httpBasic("reader", "reader-secret")))
                .andExpect(status().isOk());

        mvc.perform(post("/api/demo/laboratory/runs/unknown")
                        .with(httpBasic("reader", "reader-secret"))
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        }))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_PERMISSIONS"));
    }

    @Test
    void operatorIsAuthenticatedAndCanReachScenarioExecution() throws Exception {
        doThrow(OrderException.notFound("Unknown scenario."))
                .when(service).run("unknown", null);
        mvc.perform(post("/api/demo/laboratory/runs/unknown")
                        .with(httpBasic("operator", "operator-secret"))
                        .with(csrf())
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        }))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
