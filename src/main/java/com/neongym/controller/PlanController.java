package com.neongym.controller;

import com.neongym.dto.PlanForm;
import com.neongym.dto.PlanSummary;
import com.neongym.dto.StatusFilter;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.service.PlanService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Planes de membresía. El listado es visible para todos los usuarios;
 * crear, editar y cambiar el estado está restringido a ADMIN en SecurityConfig.
 */
@Controller
@RequestMapping("/plans")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @InitBinder("form")
    void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "all") String status, Model model) {
        StatusFilter filter = StatusFilter.fromParam(status);
        model.addAttribute("plans", planService.list(filter));
        model.addAttribute("status", filter.param());
        return "plans/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new PlanForm());
        return "plans/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") PlanForm form, BindingResult result,
                         RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return "plans/form";
        }
        try {
            PlanSummary created = planService.create(form);
            redirect.addFlashAttribute("successMessage", "Plan «" + created.name() + "» creado correctamente");
            return "redirect:/plans";
        } catch (DuplicateResourceException ex) {
            result.rejectValue(ex.getField(), "duplicate", ex.getMessage());
            return "plans/form";
        }
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("planId", id);
        model.addAttribute("form", planService.getForm(id));
        return "plans/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") PlanForm form,
                         BindingResult result, Model model, RedirectAttributes redirect) {
        model.addAttribute("planId", id);
        if (result.hasErrors()) {
            return "plans/form";
        }
        try {
            PlanSummary updated = planService.update(id, form);
            redirect.addFlashAttribute("successMessage", "Plan «" + updated.name() + "» actualizado correctamente");
            return "redirect:/plans";
        } catch (DuplicateResourceException ex) {
            result.rejectValue(ex.getField(), "duplicate", ex.getMessage());
            return "plans/form";
        }
    }

    @PostMapping("/{id}/activate")
    public String activate(@PathVariable Long id, RedirectAttributes redirect) {
        PlanSummary plan = planService.setActive(id, true);
        redirect.addFlashAttribute("successMessage", "Plan «" + plan.name() + "» activado");
        return "redirect:/plans";
    }

    @PostMapping("/{id}/deactivate")
    public String deactivate(@PathVariable Long id, RedirectAttributes redirect) {
        PlanSummary plan = planService.setActive(id, false);
        redirect.addFlashAttribute("successMessage",
                "Plan «" + plan.name() + "» desactivado. Ya no podrá asignarse a nuevas membresías");
        return "redirect:/plans";
    }
}
