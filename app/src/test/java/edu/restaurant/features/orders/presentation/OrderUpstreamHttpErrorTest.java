package edu.restaurant.features.orders.presentation;

import static org.mockito.Mockito.doThrow;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.restaurant.features.orders.application.OrderApplicationService;
import edu.restaurant.features.orders.application.PaymentOperation;
import edu.restaurant.features.payments.application.PaymentDependencyException;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.infrastructure.DemoSecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = OrdersController.class)
@Import({DemoSecurityConfiguration.class, CorrelationIdFilter.class})
@ActiveProfiles("local")
class OrderUpstreamHttpErrorTest {
    @Autowired private MockMvc mvc;
    @MockBean private OrderApplicationService orders;
    @MockBean private PaymentOperation paymentOperation;

    @Test
    void invalidUpstreamResponseReturnsSafe502AndCorrelatesRequest() throws Exception {
        doThrow(PaymentDependencyException.invalidResponse(new IllegalArgumentException("private provider body")))
                .when(paymentOperation).confirmPayment(7, "credit", "operation-7", false);

        mvc.perform(post("/api/orders/7/payments")
                        .header(CorrelationIdFilter.HEADER, "upstream-http-502")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"paymentMethod\":\"credit\",\"idempotencyKey\":\"operation-7\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("UPSTREAM_INVALID_RESPONSE"))
                .andExpect(jsonPath("$.message", not(containsString("private provider body"))))
                .andExpect(jsonPath("$.requestId").value("upstream-http-502"))
                .andExpect(header().string(CorrelationIdFilter.HEADER, "upstream-http-502"));
    }

    @Test
    void upstreamTimeoutReturns504() throws Exception {
        doThrow(PaymentDependencyException.timeout(new IllegalStateException("private timeout detail")))
                .when(paymentOperation).confirmPayment(7, "credit", "operation-8", false);

        mvc.perform(post("/api/orders/7/payments")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"paymentMethod\":\"credit\",\"idempotencyKey\":\"operation-8\"}"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("UPSTREAM_TIMEOUT"))
                .andExpect(jsonPath("$.message", not(containsString("private timeout detail"))));
    }
}
