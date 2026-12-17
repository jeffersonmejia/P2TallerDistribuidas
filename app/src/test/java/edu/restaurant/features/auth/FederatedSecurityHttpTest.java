package edu.restaurant.features.auth;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.features.audit.application.AuditReadPort;
import edu.restaurant.features.auth.infrastructure.config.AuthIoCConfiguration;
import edu.restaurant.features.auth.infrastructure.security.FederatedSecurityConfiguration;
import edu.restaurant.features.auth.presentation.AuthController;
import edu.restaurant.features.auth.presentation.AuthExceptionHandler;
import edu.restaurant.features.auth.presentation.SecureApiController;
import edu.restaurant.features.orders.application.OrderApplicationService;
import edu.restaurant.features.orders.application.OrderPage;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AuthController.class, SecureApiController.class})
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
        "security.federated.jwt.expires-in-seconds=900"
})
class FederatedSecurityHttpTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private OrderApplicationService orderApplicationService;
    @MockBean private AuditReadPort auditReadPort;

    @Test
    void enforcesAuthenticationRbacAndPostLogoutRevocation() throws Exception {
        when(orderApplicationService.list(anyString(), anyInt(), anyInt()))
                .thenReturn(new OrderPage(List.of(), 0, 10, 0, 0));
        when(auditReadPort.latest(anyInt())).thenReturn(List.of());

        // 1. Public status endpoint
        mvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers.localJwt").value(true));

        // 2. Unauthenticated access to protected resource -> 401
        mvc.perform(get("/api/secure/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        // 3. Issue viewer JWT -> can read orders (200), forbidden on audit-logs (403) and checkpoint (403)
        String viewerToken = issueToken("viewer");
        mvc.perform(get("/api/secure/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticatedAs.role").value("viewer"));

        mvc.perform(get("/api/secure/audit-logs").header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_PERMISSIONS"));

        mvc.perform(post("/api/secure/orders/checkpoint").header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_PERMISSIONS"));

        // 4. Issue admin JWT -> allowed on audit-logs (200) and checkpoint (200)
        String adminToken = issueToken("admin");
        mvc.perform(get("/api/secure/audit-logs").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticatedAs.role").value("admin"));

        mvc.perform(post("/api/secure/orders/checkpoint").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKPOINT_RECORDED"));

        // 5. Logout revokes token -> subsequent request returns 401 TOKEN_REVOKED
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenRevoked").value(true));

        mvc.perform(get("/api/secure/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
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
