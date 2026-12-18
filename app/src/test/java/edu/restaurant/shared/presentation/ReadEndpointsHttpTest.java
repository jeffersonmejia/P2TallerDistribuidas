package edu.restaurant.shared.presentation;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.restaurant.features.audit.application.AuditEventView;
import edu.restaurant.features.audit.application.AuditReadPort;
import edu.restaurant.features.audit.presentation.AuditController;
import edu.restaurant.features.catalog.application.MenuItemData;
import edu.restaurant.features.catalog.application.MenuQueryPort;
import edu.restaurant.features.catalog.presentation.MenuController;
import edu.restaurant.features.customers.application.CustomerData;
import edu.restaurant.features.customers.application.CustomerQueryPort;
import edu.restaurant.features.customers.presentation.CustomerController;
import edu.restaurant.shared.infrastructure.CorrelationIdFilter;
import edu.restaurant.shared.infrastructure.DemoSecurityConfiguration;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {MenuController.class, CustomerController.class, AuditController.class})
@Import({DemoSecurityConfiguration.class, CorrelationIdFilter.class, GlobalExceptionHandler.class})
class ReadEndpointsHttpTest {
    @Autowired private MockMvc mvc;
    @MockBean private MenuQueryPort menuQueryPort;
    @MockBean private CustomerQueryPort customerQueryPort;
    @MockBean private AuditReadPort auditReadPort;

    @Test
    void returnsMenuItemsCustomersAndAuditEvents() throws Exception {
        when(menuQueryPort.search("cev")).thenReturn(List.of(
                new MenuItemData(1, "Ceviche Clásico", new BigDecimal("9.50"), "Mariscos")
        ));
        when(customerQueryPort.search("ana")).thenReturn(List.of(
                new CustomerData(10, "Ana Torres", "ana@example.com", "0999999999")
        ));
        when(auditReadPort.latest(50)).thenReturn(List.of(
                new AuditEventView(1L, "ORDER_COMPLETED", "COMMITTED", 77, 15, new BigDecimal("19.00"),
                        "DEMO_OPERATOR", Instant.parse("2026-12-18T18:00:00Z"), "corr-1", "op-1")
        ));

        mvc.perform(get("/api/catalog/menu-items").param("search", "cev"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Ceviche Clásico"));

        mvc.perform(get("/api/customers").param("search", "ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Ana Torres"));

        mvc.perform(get("/api/audit/events").param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("ORDER_COMPLETED"))
                .andExpect(jsonPath("$[0].result").value("COMMITTED"));
    }

    @Test
    void rejectsOutOfRangeAuditLimitWith400() throws Exception {
        mvc.perform(get("/api/audit/events").param("limit", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
