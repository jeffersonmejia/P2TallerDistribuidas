package edu.restaurant.features.auth.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.federated")
public class FederatedAuthProperties {
    private String appBaseUrl = "http://127.0.0.1:5173";
    private final JwtProperties jwt = new JwtProperties();
    private final OAuthClientProperties google = new OAuthClientProperties();
    private final OAuthClientProperties github = new OAuthClientProperties();
    private final Auth0Properties auth0 = new Auth0Properties();

    public String getAppBaseUrl() {
        return appBaseUrl;
    }

    public void setAppBaseUrl(String appBaseUrl) {
        this.appBaseUrl = appBaseUrl;
    }

    public JwtProperties getJwt() {
        return jwt;
    }

    public OAuthClientProperties getGoogle() {
        return google;
    }

    public OAuthClientProperties getGithub() {
        return github;
    }

    public Auth0Properties getAuth0() {
        return auth0;
    }

    public static class JwtProperties {
        private String secret = "";
        private String issuer = "https://restaurant-dbms.local";
        private String audience = "https://api.restaurant-dbms.local/v1";
        private long expiresInSeconds = 900L;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public String getAudience() {
            return audience;
        }

        public void setAudience(String audience) {
            this.audience = audience;
        }

        public long getExpiresInSeconds() {
            return expiresInSeconds;
        }

        public void setExpiresInSeconds(long expiresInSeconds) {
            this.expiresInSeconds = expiresInSeconds;
        }

        public boolean isConfigured() {
            return secret != null
                    && secret.length() >= 16
                    && !secret.contains("replace-with");
        }
    }

    public static class OAuthClientProperties {
        private String clientId = "";
        private String clientSecret = "";
        private String callbackUrl = "";

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getClientSecret() {
            return clientSecret;
        }

        public void setClientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
        }

        public String getCallbackUrl() {
            return callbackUrl;
        }

        public void setCallbackUrl(String callbackUrl) {
            this.callbackUrl = callbackUrl;
        }

        public boolean isConfigured() {
            return clientId != null && !clientId.isBlank()
                    && clientSecret != null && !clientSecret.isBlank()
                    && !clientId.contains("your-")
                    && !clientId.contains("populated-after");
        }
    }

    public static class Auth0Properties extends OAuthClientProperties {
        private String domain = "";
        private String issuerBaseUrl = "";
        private String audience = "https://api.restaurant-dbms.local/v1";
        private String testAdminEmail = "admin.test@restaurant-dbms.local";
        private String testAdminPassword = "";
        private String testViewerEmail = "viewer.test@restaurant-dbms.local";
        private String testViewerPassword = "";

        public String getDomain() {
            return domain;
        }

        public void setDomain(String domain) {
            this.domain = domain;
        }

        public String getIssuerBaseUrl() {
            if (issuerBaseUrl != null && !issuerBaseUrl.isBlank()) {
                return issuerBaseUrl.endsWith("/") ? issuerBaseUrl : issuerBaseUrl + "/";
            }
            if (domain != null && !domain.isBlank() && !domain.contains("your-tenant")) {
                return "https://" + domain + "/";
            }
            return "";
        }

        public void setIssuerBaseUrl(String issuerBaseUrl) {
            this.issuerBaseUrl = issuerBaseUrl;
        }

        public String getAudience() {
            return audience;
        }

        public void setAudience(String audience) {
            this.audience = audience;
        }

        public String getTestAdminEmail() {
            return testAdminEmail;
        }

        public void setTestAdminEmail(String testAdminEmail) {
            this.testAdminEmail = testAdminEmail;
        }

        public String getTestAdminPassword() {
            return testAdminPassword;
        }

        public void setTestAdminPassword(String testAdminPassword) {
            this.testAdminPassword = testAdminPassword;
        }

        public String getTestViewerEmail() {
            return testViewerEmail;
        }

        public void setTestViewerEmail(String testViewerEmail) {
            this.testViewerEmail = testViewerEmail;
        }

        public String getTestViewerPassword() {
            return testViewerPassword;
        }

        public void setTestViewerPassword(String testViewerPassword) {
            this.testViewerPassword = testViewerPassword;
        }

        public String resolvedJwksUri() {
            String issuer = getIssuerBaseUrl();
            if (issuer.isBlank()) {
                return "";
            }
            return issuer + ".well-known/jwks.json";
        }

        public boolean isJwksConfigured() {
            String issuer = getIssuerBaseUrl();
            return !issuer.isBlank()
                    && !issuer.contains("your-tenant")
                    && audience != null && !audience.isBlank();
        }

        @Override
        public boolean isConfigured() {
            return domain != null && !domain.isBlank()
                    && !domain.contains("your-tenant")
                    && super.isConfigured();
        }
    }
}
