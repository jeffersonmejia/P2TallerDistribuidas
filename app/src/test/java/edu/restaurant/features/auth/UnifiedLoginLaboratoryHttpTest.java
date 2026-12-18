package edu.restaurant.features.auth;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.audit.application.AuditReadPort;
import edu.restaurant.features.auth.infrastructure.config.AuthIoCConfiguration;
import edu.restaurant.features.auth.infrastructure.security.FederatedSecurityConfiguration;
import edu.restaurant.features.auth.presentation.AuthController;
import edu.restaurant.features.auth.presentation.AuthExceptionHandler;
import edu.restaurant.features.demonstrations.application.DemoPersistenceProbePort;
import edu.restaurant.features.demonstrations.application.DemonstrationApplicationService;
import edu.restaurant.features.demonstrations.presentation.DemonstrationController;
import edu.restaurant.features.orders.application.OrderApplicationService;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.infrastructure.DemoSecurityConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AuthController.class, DemonstrationController.class})
@ActiveProfiles("demo")
@Import({
        AuthIoCConfiguration.class,
        FederatedSecurityConfiguration.class,
        DemoSecurityConfiguration.class,
        CorrelationIdFilter.class,
        AuthExceptionHandler.class
})
@TestPropertySource(properties = {
        "security.federated.jwt.secret=http-test-hs256-signing-secret-key-32-chars",
        "security.federated.jwt.issuer=https://restaurant-dbms.local",
        "security.federated.jwt.audience=https://api.restaurant-dbms.local/v1",
        "security.federated.jwt.expires-in-seconds=900",
        "security.federated.app-base-url=http://127.0.0.1:5173"
})
class UnifiedLoginLaboratoryHttpTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private DemonstrationApplicationService demonstrationService;
    @MockBean private DemoPersistenceProbePort persistenceProbe;
    @MockBean private OrderApplicationService orderApplicationService;
    @MockBean private AuditReadPort auditReadPort;

    @Test
    void rejectsOAuthCallbackWithInvalidState() throws Exception {
        mvc.perform(get("/api/auth/google/callback")
                        .param("code", "fake-code")
                        .param("state", "tampered-state"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("authError=invalid_oauth_state")));
    }

    @Test
    void unifiedLoginGrantsRoleBasedLaboratoryAccessAndRevokesOnLogout() throws Exception {
        when(demonstrationService.scenarios()).thenReturn(List.of());

        // 1. Unauthenticated request to laboratory -> 401
        mvc.perform(get("/api/demo/laboratory/scenarios"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        // 2. Viewer JWT from single login can read scenarios (200) but cannot execute runs (403)
        String viewerToken = issueToken("viewer");
        mvc.perform(get("/api/demo/laboratory/scenarios")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isOk());

        mvc.perform(post("/api/demo/laboratory/runs/crud")
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_PERMISSIONS"));

        // 3. Admin JWT from single login can read scenarios (200) and is revoked after logout (401)
        String adminToken = issueToken("admin");
        mvc.perform(get("/api/demo/laboratory/scenarios")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenRevoked").value(true));

        mvc.perform(get("/api/demo/laboratory/scenarios")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REVOKED"));
    }

    private String issueToken(String role) throws Exception {
        String response = mvc.perform(post("/api/auth/jwt/issue")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"" + role + "\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode root = objectMapper.readTree(response);
        return root.get("accessToken").asText();
    }
}
