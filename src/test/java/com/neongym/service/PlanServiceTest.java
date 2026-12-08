package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neongym.dto.PlanForm;
import com.neongym.dto.PlanSummary;
import com.neongym.entity.MembershipPlan;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.MembershipPlanRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlanServiceTest {

    @Mock
    private MembershipPlanRepository repository;

    private PlanService service;

    @BeforeEach
    void setUp() {
        service = new PlanService(repository);
    }

    @Test
    void createCleansNameAndStoresPriceWithTwoDecimals() {
        when(repository.save(any(MembershipPlan.class))).thenAnswer(inv -> inv.getArgument(0));

        PlanSummary created = service.create(form("  Plan   Mensual ", 30, "25"));

        assertThat(created.name()).isEqualTo("Plan Mensual");
        assertThat(created.durationDays()).isEqualTo(30);
        assertThat(created.price()).isEqualByComparingTo("25.00").hasScaleOf(2);
        assertThat(created.description()).isNull();
        assertThat(created.active()).isTrue();
    }

    @Test
    void createRejectsDuplicateNameIgnoringCase() {
        when(repository.existsByNameIgnoreCase("mensual")).thenReturn(true);

        assertThatThrownBy(() -> service.create(form("mensual", 30, "25.00")))
                .isInstanceOf(DuplicateResourceException.class)
                .extracting("field").isEqualTo("name");
        verify(repository, never()).save(any());
    }

    @Test
    void updateChangesValuesAndAllowsKeepingOwnName() {
        MembershipPlan plan = new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00"));
        when(repository.findById(1L)).thenReturn(Optional.of(plan));

        service.update(1L, form("Mensual", 31, "27.50"));

        assertThat(plan.getDurationDays()).isEqualTo(31);
        assertThat(plan.getPrice()).isEqualByComparingTo("27.50");
    }

    @Test
    void updateRejectsNameOfAnotherPlan() {
        when(repository.findById(1L)).thenReturn(Optional.of(new MembershipPlan("Mensual", null, 30, BigDecimal.TEN)));
        when(repository.existsByNameIgnoreCaseAndIdNot("Anual", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, form("Anual", 30, "10.00")))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void togglesActiveAndFailsForMissingPlan() {
        MembershipPlan plan = new MembershipPlan("Mensual", null, 30, BigDecimal.TEN);
        when(repository.findById(1L)).thenReturn(Optional.of(plan));
        when(repository.findById(2L)).thenReturn(Optional.empty());

        service.setActive(1L, false);
        assertThat(plan.isActive()).isFalse();
        assertThatThrownBy(() -> service.setActive(2L, true)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static PlanForm form(String name, int days, String price) {
        PlanForm f = new PlanForm();
        f.setName(name);
        f.setDurationDays(days);
        f.setPrice(new BigDecimal(price));
        return f;
    }
}
