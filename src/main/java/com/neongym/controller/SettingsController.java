package com.neongym.controller;

import com.neongym.dto.SettingsForm;
import com.neongym.dto.StatusFilter;
import com.neongym.service.Money;
import com.neongym.service.PlanService;
import com.neongym.service.SettingsService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Configuración del sistema: monto de la matrícula. Solo ADMIN (ver SecurityConfig). */
@Controller
@RequestMapping("/settings")
public class SettingsController {

    private final SettingsService settingsService;
    private final PlanService planService;

    public SettingsController(SettingsService settingsService, PlanService planService) {
        this.settingsService = settingsService;
        this.planService = planService;
    }

    @GetMapping
    public String show(Model model) {
        SettingsForm form = new SettingsForm();
        form.setEnrollmentFee(settingsService.enrollmentFee());
        model.addAttribute("form", form);
        return prepare(model);
    }

    @PostMapping
    public String update(@Valid @ModelAttribute("form") SettingsForm form, BindingResult result, Model model,
                         Principal principal, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return prepare(model);
        }
        settingsService.updateEnrollmentFee(form.getEnrollmentFee(), principal.getName());
        redirect.addFlashAttribute("successMessage", "Matrícula actualizada a " + Money.format(form.getEnrollmentFee())
                + ". Se aplica a los clientes que paguen su primera membresía a partir de ahora");
        return "redirect:/settings";
    }

    private String prepare(Model model) {
        SettingsService.SettingsView current = settingsService.view();
        model.addAttribute("updatedAt", current.updatedAt());
        model.addAttribute("updatedBy", current.updatedBy());
        model.addAttribute("plans", planService.list(StatusFilter.ACTIVE));
        return "settings/index";
    }
}
