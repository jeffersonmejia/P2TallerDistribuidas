package edu.restaurant.features.auth;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.restaurant.features.audit.application.AuditReadPort;
import edu.restaurant.features.auth.application.OAuth2CallbackResult;
import edu.restaurant.features.auth.application.OAuth2ProviderClientPort;
import edu.restaurant.features.auth.domain.AuthProvider;
import edu.restaurant.features.auth.domain.AuthRole;
import edu.restaurant.features.auth.domain.AuthenticatedPrincipal;
import edu.restaurant.features.auth.infrastructure.config.AuthIoCConfiguration;
import edu.restaurant.features.auth.infrastructure.security.FederatedSecurityConfiguration;
import edu.restaurant.features.auth.infrastructure.security.FederatedSessionAuthenticationFilter;
import edu.restaurant.features.auth.presentation.AuthController;
import edu.restaurant.features.auth.presentation.AuthExceptionHandler;
import edu.restaurant.features.auth.presentation.SecureApiController;
import edu.restaurant.features.demonstrations.application.DemoPersistenceProbePort;
import edu.restaurant.features.demonstrations.application.DemonstrationApplicationService;
import edu.restaurant.features.demonstrations.presentation.DemonstrationController;
import edu.restaurant.features.orders.application.OrderApplicationService;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.infrastructure.DemoSecurityConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest(controllers = {AuthController.class, SecureApiController.class, DemonstrationController.class})
@ActiveProfiles("demo")
@Import({
        AuthIoCConfiguration.class,
        OAuthSessionFlowHttpTest.StubGoogleProviderConfig.class,
        FederatedSecurityConfiguration.class,
        DemoSecurityConfiguration.class,
        CorrelationIdFilter.class,
        AuthExceptionHandler.class
})
@TestPropertySource(properties = {
        "spring.main.allow-bean-definition-overriding=true",
        "security.federated.jwt.secret=http-test-hs256-signing-secret-key-32-chars",
        "security.federated.jwt.issuer=https://restaurant-dbms.local",
        "security.federated.jwt.audience=https://api.restaurant-dbms.local/v1",
        "security.federated.jwt.expires-in-seconds=900",
        "security.federated.app-base-url=http://127.0.0.1:5173"
})
class OAuthSessionFlowHttpTest {
    @Autowired private MockMvc mvc;
    @MockBean private DemonstrationApplicationService demonstrationService;
    @MockBean private DemoPersistenceProbePort persistenceProbe;
    @MockBean private OrderApplicationService orderApplicationService;
    @MockBean private AuditReadPort auditReadPort;

    @TestConfiguration
    static class StubGoogleProviderConfig {
        @Bean(name = "googleOAuth2ClientPort")
        @Primary
        OAuth2ProviderClientPort stubGoogleProvider() {
            return new OAuth2ProviderClientPort() {
                @Override
                public AuthProvider provider() {
                    return AuthProvider.GOOGLE;
                }

                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public String buildAuthorizationUrl(String state) {
                    return "https://accounts.google.com/o/oauth2/v2/auth?state=" + state;
                }

                @Override
                public OAuth2CallbackResult exchangeCodeAndFetchProfile(String authorizationCode) {
                    AuthenticatedPrincipal googleUser = new AuthenticatedPrincipal(
                            "google-sub-1",
                            AuthProvider.GOOGLE,
                            "Google OIDC",
                            "Jefferson Mejía",
                            "jefferson@example.com",
                            true,
                            null,
                            AuthRole.ADMIN,
                            AuthRole.ADMIN.defaultPermissions(),
                            "https://accounts.google.com",
                            "client-id",
                            null,
                            Instant.now().plusSeconds(3600),
                            Instant.now()
                    );
                    return new OAuth2CallbackResult(googleUser, null, true);
                }
            };
        }
    }

    @Test
    void completesOAuthLoginCreatesHttpSessionAndAuthenticatesProtectedAndLaboratoryRoutes() throws Exception {
        when(demonstrationService.scenarios()).thenReturn(List.of());

        // 1. Start OAuth login -> redirects to provider and stores state in HttpSession
        MvcResult startResult = mvc.perform(get("/api/auth/google"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("https://accounts.google.com")))
                .andReturn();

        MockHttpSession session = (MockHttpSession) startResult.getRequest().getSession(false);
        String state = (String) session.getAttribute(FederatedSessionAuthenticationFilter.SESSION_OAUTH_STATE_PREFIX + "google");

        // 2. Complete OAuth callback with matching state -> redirects to frontend and populates session
        mvc.perform(get("/api/auth/google/callback")
                        .session(session)
                        .param("code", "valid-oauth-code")
                        .param("state", state))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/security?login=google")));

        // 3. Same HttpSession authenticates /api/auth/status, /api/secure/profile and /api/demo/laboratory/scenarios
        mvc.perform(get("/api/auth/status").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.user.name").value("Jefferson Mejía"));

        mvc.perform(get("/api/secure/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.principal.provider").value("GOOGLE"));

        mvc.perform(get("/api/demo/laboratory/scenarios").session(session))
                .andExpect(status().isOk());

        // 4. Logout invalidates the session -> protected route returns 401
        mvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isOk());

        mvc.perform(get("/api/secure/profile"))
                .andExpect(status().isUnauthorized());
    }
}
