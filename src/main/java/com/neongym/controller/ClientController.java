package com.neongym.controller;

import com.neongym.controller.support.PageLinks;
import com.neongym.dto.ClientForm;
import com.neongym.dto.ClientSummary;
import com.neongym.dto.StatusFilter;
import com.neongym.entity.DocumentType;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.service.ClientService;
import com.neongym.service.MembershipService;
import com.neongym.service.PaymentService;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.data.domain.Page;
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

/** Gestión de clientes (ADMIN y EMPLOYEE). */
@Controller
@RequestMapping("/clients")
public class ClientController {

    private final ClientService clientService;
    private final MembershipService membershipService;
    private final PaymentService paymentService;

    public ClientController(ClientService clientService, MembershipService membershipService,
                            PaymentService paymentService) {
        this.clientService = clientService;
        this.membershipService = membershipService;
        this.paymentService = paymentService;
    }

    /** Campos de texto vacíos o con solo espacios llegan como null (para validar los opcionales). */
    @InitBinder("form")
    void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "all") String status,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        StatusFilter filter = StatusFilter.fromParam(status);
        Page<ClientSummary> clients = clientService.search(q, filter, page);

        Map<String, String> filters = new LinkedHashMap<>();
        filters.put("q", q.trim());
        filters.put("status", filter == StatusFilter.ALL ? null : filter.param());

        model.addAttribute("clients", clients);
        model.addAttribute("q", q.trim());
        model.addAttribute("status", filter.param());
        model.addAttribute("pageBaseUrl", PageLinks.baseUrl("/clients", filters));
        return "clients/list";
    }

    @ModelAttribute("documentTypes")
    public DocumentType[] documentTypes() {
        return DocumentType.values();
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new ClientForm());
        return "clients/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") ClientForm form, BindingResult result,
                         RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return "clients/form";
        }
        try {
            ClientSummary created = clientService.create(form);
            redirect.addFlashAttribute("successMessage", "Cliente «" + created.fullName() + "» registrado correctamente");
            return "redirect:/clients/" + created.id();
        } catch (DuplicateResourceException ex) {
            result.rejectValue(ex.getField(), "duplicate", ex.getMessage());
            return "clients/form";
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("client", clientService.findById(id));
        model.addAttribute("memberships", membershipService.historyForClient(id));
        model.addAttribute("payments", paymentService.historyForClient(id));
        model.addAttribute("enrollment", paymentService.enrollmentOf(id));
        return "clients/detail";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("clientId", id);
        model.addAttribute("form", clientService.getForm(id));
        return "clients/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") ClientForm form,
                         BindingResult result, Model model, RedirectAttributes redirect) {
        model.addAttribute("clientId", id);
        if (result.hasErrors()) {
            return "clients/form";
        }
        try {
            clientService.update(id, form);
            redirect.addFlashAttribute("successMessage", "Datos del cliente actualizados correctamente");
            return "redirect:/clients/" + id;
        } catch (DuplicateResourceException ex) {
            result.rejectValue(ex.getField(), "duplicate", ex.getMessage());
            return "clients/form";
        }
    }

    @PostMapping("/{id}/activate")
    public String activate(@PathVariable Long id, RedirectAttributes redirect) {
        clientService.setActive(id, true);
        redirect.addFlashAttribute("successMessage", "Cliente activado");
        return "redirect:/clients/" + id;
    }

    @PostMapping("/{id}/deactivate")
    public String deactivate(@PathVariable Long id, RedirectAttributes redirect) {
        clientService.setActive(id, false);
        redirect.addFlashAttribute("successMessage", "Cliente desactivado");
        return "redirect:/clients/" + id;
    }
}
