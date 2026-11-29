package edu.restaurant.shared.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.restaurant.shared.presentation.ApiError;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiRateLimitFilterTest {
    @Test
    void rejectsRequestsAfterTheConfiguredPerClientWindowLimit() throws Exception {
        ApiRateLimitFilter filter = new ApiRateLimitFilter(new ObjectMapper().findAndRegisterModules(), 2, 60);
        MDC.put(CorrelationIdFilter.MDC_KEY, "rate-limit-request");
        try {
            for (int index = 0; index < 2; index++) {
                MockHttpServletRequest request = request();
                MockHttpServletResponse response = new MockHttpServletResponse();
                filter.doFilter(request, response, (req, res) -> { });
                assertThat(response.getStatus()).isEqualTo(200);
            }

            MockHttpServletResponse limited = new MockHttpServletResponse();
            filter.doFilter(request(), limited, (req, res) -> { });

            assertThat(limited.getStatus()).isEqualTo(429);
            ApiError error = new ObjectMapper().findAndRegisterModules().readValue(limited.getContentAsByteArray(), ApiError.class);
            assertThat(error.code()).isEqualTo("RATE_LIMIT_EXCEEDED");
            assertThat(error.requestId()).isEqualTo("rate-limit-request");
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/orders");
        request.setRemoteAddr("127.0.0.5");
        return request;
    }
}
