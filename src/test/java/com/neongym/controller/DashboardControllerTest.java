package com.neongym.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.neongym.entity.Membership;
import com.neongym.entity.PaymentMethod;
import com.neongym.support.IntegrationTest;
import com.neongym.support.TestFixtures;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@Transactional
@WithMockUser(username = "empleado", roles = "EMPLOYEE")
class DashboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TestFixtures data;

    @Test
    void showsEmptyStatesWithoutData() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No hay membresías por vencer")))
                .andExpect(content().string(containsString("Aún no hay pagos registrados")));
    }

    @Test
    void showsIndicatorsAndListsFromDatabase() throws Exception {
        LocalDate today = data.today();
        Membership m = data.membership(data.client("Beto", "Pronto"), data.plan("Mensual", 30, "1250.00"),
                today.minusDays(29), today);
        data.payment(m, "1000.50", today, PaymentMethod.TRANSFER, "T-9");

        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("$1,000.50")))   // ingresos y último pago
                .andExpect(content().string(containsString("$249.50")))     // saldo pendiente
                .andExpect(content().string(containsString("Beto Pronto")))
                .andExpect(content().string(containsString("Vence hoy")))
                .andExpect(content().string(containsString("Transferencia")));
    }
}
