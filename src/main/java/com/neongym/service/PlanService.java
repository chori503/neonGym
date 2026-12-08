package com.neongym.service;

import com.neongym.dto.PlanForm;
import com.neongym.dto.PlanSummary;
import com.neongym.dto.StatusFilter;
import com.neongym.entity.MembershipPlan;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.MembershipPlanRepository;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestión de planes de membresía. Cambiar el precio de un plan no altera las membresías ya
 * asignadas: cada membresía guarda su propio precio aplicado.
 */
@Service
@Transactional
public class PlanService {

    private final MembershipPlanRepository repository;

    public PlanService(MembershipPlanRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<PlanSummary> list(StatusFilter status) {
        return repository.findByStatus(status.active()).stream().map(PlanSummary::from).toList();
    }

    @Transactional(readOnly = true)
    public PlanForm getForm(Long id) {
        MembershipPlan plan = getPlan(id);
        PlanForm form = new PlanForm();
        form.setName(plan.getName());
        form.setDescription(plan.getDescription());
        form.setDurationDays(plan.getDurationDays());
        form.setPrice(plan.getPrice());
        return form;
    }

    public PlanSummary create(PlanForm form) {
        String name = clean(form.getName());
        if (repository.existsByNameIgnoreCase(name)) {
            throw duplicateName();
        }
        MembershipPlan plan = new MembershipPlan(name, blankToNull(form.getDescription()), form.getDurationDays(),
                form.getPrice().setScale(2, RoundingMode.UNNECESSARY));
        return PlanSummary.from(repository.save(plan));
    }

    public PlanSummary update(Long id, PlanForm form) {
        MembershipPlan plan = getPlan(id);
        String name = clean(form.getName());
        if (repository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw duplicateName();
        }
        plan.setName(name);
        plan.setDescription(blankToNull(form.getDescription()));
        plan.setDurationDays(form.getDurationDays());
        plan.setPrice(form.getPrice().setScale(2, RoundingMode.UNNECESSARY));
        return PlanSummary.from(plan);
    }

    public PlanSummary setActive(Long id, boolean active) {
        MembershipPlan plan = getPlan(id);
        plan.setActive(active);
        return PlanSummary.from(plan);
    }

    /** Para otros servicios (p. ej. membresías): obtiene la entidad o lanza 404. */
    @Transactional(readOnly = true)
    public MembershipPlan getPlan(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El plan solicitado no existe"));
    }

    private static DuplicateResourceException duplicateName() {
        return new DuplicateResourceException("name", "Ya existe un plan con ese nombre");
    }

    private static String clean(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
