package com.neongym.controller;

import com.neongym.controller.support.PageLinks;
import com.neongym.dto.ClientSummary;
import com.neongym.dto.MembershipForm;
import com.neongym.dto.MembershipView;
import com.neongym.dto.StatusFilter;
import com.neongym.entity.MembershipStatus;
import com.neongym.exception.BusinessException;
import com.neongym.service.ClientService;
import com.neongym.service.MembershipService;
import com.neongym.service.PlanService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Membresías: listado con filtros, asignación de planes y cancelación (esta última solo ADMIN). */
@Controller
@RequestMapping("/memberships")
public class MembershipController {

    private final MembershipService membershipService;
    private final ClientService clientService;
    private final PlanService planService;

    public MembershipController(MembershipService membershipService, ClientService clientService,
                                PlanService planService) {
        this.membershipService = membershipService;
        this.clientService = clientService;
        this.planService = planService;
    }

    @ModelAttribute("statuses")
    public MembershipStatus[] statuses() {
        return MembershipStatus.values();
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "all") String status,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        MembershipStatus filter = MembershipStatus.fromParam(status);
        Map<String, String> filters = new LinkedHashMap<>();
        filters.put("q", q.trim());
        filters.put("status", filter == null ? null : filter.param());

        model.addAttribute("memberships", membershipService.search(q, filter, page));
        model.addAttribute("q", q.trim());
        model.addAttribute("status", filter == null ? "all" : filter.param());
        model.addAttribute("pageBaseUrl", PageLinks.baseUrl("/memberships", filters));
        return "memberships/list";
    }

    /** Sin cliente: muestra el buscador de clientes activos. Con cliente: el formulario de asignación. */
    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) Long clientId,
                          @RequestParam(defaultValue = "") String q,
                          @RequestParam(defaultValue = "0") int page,
                          Model model, RedirectAttributes redirect) {
        if (clientId == null) {
            Map<String, String> filters = new LinkedHashMap<>();
            filters.put("q", q.trim());
            model.addAttribute("clients", clientService.search(q, StatusFilter.ACTIVE, page));
            model.addAttribute("q", q.trim());
            model.addAttribute("pageBaseUrl", PageLinks.baseUrl("/memberships/new", filters));
            return "memberships/select-client";
        }
        ClientSummary client = clientService.findById(clientId);
        if (!client.active()) {
            redirect.addFlashAttribute("errorMessage", "No se puede asignar una membresía a un cliente inactivo");
            return "redirect:/clients/" + clientId;
        }
        MembershipForm form = new MembershipForm();
        form.setClientId(clientId);
        form.setStartDate(membershipService.suggestStartDate(clientId));
        model.addAttribute("form", form);
        return prepareForm(client, model);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") MembershipForm form, BindingResult result,
                         Model model, Principal principal, RedirectAttributes redirect) {
        if (form.getClientId() == null) {
            return "redirect:/memberships/new";
        }
        ClientSummary client = clientService.findById(form.getClientId());
        if (result.hasErrors()) {
            return prepareForm(client, model);
        }
        try {
            MembershipView created = membershipService.assign(form, principal.getName());
            redirect.addFlashAttribute("successMessage", "Membresía «" + created.planName() + "» asignada a "
                    + created.clientName() + " (" + created.remainingText().toLowerCase() + ")");
            return "redirect:/clients/" + created.clientId();
        } catch (BusinessException ex) {
            result.reject("business", ex.getMessage());
            return prepareForm(client, model);
        }
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, RedirectAttributes redirect) {
        MembershipView cancelled = membershipService.cancel(id);
        redirect.addFlashAttribute("successMessage", "Membresía «" + cancelled.planName() + "» de "
                + cancelled.clientName() + " cancelada");
        return "redirect:/clients/" + cancelled.clientId();
    }

    private String prepareForm(ClientSummary client, Model model) {
        model.addAttribute("client", client);
        model.addAttribute("plans", planService.list(StatusFilter.ACTIVE));
        model.addAttribute("history", membershipService.historyForClient(client.id()));
        model.addAttribute("minStartDate", membershipService.minStartDate());
        model.addAttribute("maxStartDate", membershipService.maxStartDate());
        return "memberships/form";
    }
}
