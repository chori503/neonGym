package com.neongym.controller;

import com.neongym.controller.support.PageLinks;
import com.neongym.dto.MembershipView;
import com.neongym.dto.PaymentFilter;
import com.neongym.dto.PaymentForm;
import com.neongym.dto.PaymentReceipt;
import com.neongym.dto.PaymentView;
import com.neongym.dto.VoidPaymentForm;
import com.neongym.entity.PaymentConcept;
import com.neongym.entity.PaymentMethod;
import com.neongym.exception.BusinessException;
import com.neongym.exception.InvalidFieldException;
import com.neongym.service.MembershipService;
import com.neongym.service.Money;
import com.neongym.service.PaymentService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.security.Principal;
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

/** Registro y consulta de pagos (ADMIN y EMPLOYEE). Anulación solo ADMIN (ver SecurityConfig). */
@Controller
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final MembershipService membershipService;

    public PaymentController(PaymentService paymentService, MembershipService membershipService) {
        this.paymentService = paymentService;
        this.membershipService = membershipService;
    }

    @InitBinder("form")
    void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @ModelAttribute("methods")
    public PaymentMethod[] methods() {
        return PaymentMethod.values();
    }

    @ModelAttribute("concepts")
    public PaymentConcept[] concepts() {
        return PaymentConcept.values();
    }

    @ModelAttribute("states")
    public PaymentFilter.State[] states() {
        return PaymentFilter.State.values();
    }

    @GetMapping
    public String list(@ModelAttribute("filter") PaymentFilter filter, BindingResult result,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        if (filter.isInvertedRange()) {
            result.reject("range", "La fecha inicial no puede ser posterior a la fecha final");
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("q", filter.getQ());
        params.put("from", filter.getFrom() == null ? null : filter.getFrom().toString());
        params.put("to", filter.getTo() == null ? null : filter.getTo().toString());
        params.put("method", filter.getMethod() == null ? null : filter.getMethod().name());
        params.put("state", filter.getState() == PaymentFilter.State.VALID ? null : filter.getState().name());
        params.put("concept", filter.getConcept() == null ? null : filter.getConcept().name());
        model.addAttribute("pageBaseUrl", PageLinks.baseUrl("/payments", params));

        if (result.hasErrors()) {
            // Filtros inválidos: se informa el error y no se ejecuta la consulta
            model.addAttribute("payments", Page.<PaymentView>empty());
            model.addAttribute("total", BigDecimal.ZERO);
            return "payments/list";
        }
        model.addAttribute("payments", paymentService.search(filter, page));
        model.addAttribute("total", paymentService.total(filter));
        return "payments/list";
    }

    /** Sin membresía: lista las membresías con saldo pendiente. Con membresía: el formulario de pago. */
    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) Long membershipId,
                          @RequestParam(defaultValue = "") String q,
                          @RequestParam(defaultValue = "0") int page,
                          Model model, RedirectAttributes redirect) {
        if (membershipId == null) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("q", q.trim());
            model.addAttribute("memberships", membershipService.searchWithPendingBalance(q, page));
            model.addAttribute("q", q.trim());
            model.addAttribute("pageBaseUrl", PageLinks.baseUrl("/payments/new", params));
            return "payments/select-membership";
        }
        MembershipView membership = membershipService.findById(membershipId);
        if (!membership.canReceivePayment()) {
            redirect.addFlashAttribute("errorMessage", cannotPayReason(membership));
            return "redirect:/clients/" + membership.clientId();
        }
        PaymentForm form = new PaymentForm();
        form.setMembershipId(membershipId);
        form.setPaymentDate(paymentService.today());
        form.setMethod(PaymentMethod.CASH);
        model.addAttribute("form", form);
        return prepareForm(membership, model);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") PaymentForm form, BindingResult result,
                         Model model, Principal principal, RedirectAttributes redirect) {
        if (form.getMembershipId() == null) {
            return "redirect:/payments/new";
        }
        MembershipView membership = membershipService.findById(form.getMembershipId());
        if (result.hasErrors()) {
            return prepareForm(membership, model);
        }
        try {
            PaymentReceipt receipt = paymentService.register(form, principal.getName());
            redirect.addFlashAttribute("successMessage", "Pago de " + Money.format(receipt.total())
                    + " registrado para " + receipt.clientName() + " (membresía " + receipt.planName() + " "
                    + Money.format(receipt.membershipAmount())
                    + (receipt.includesEnrollment() ? " + matrícula " + Money.format(receipt.enrollmentAmount()) : "")
                    + ")");
            return "redirect:/clients/" + receipt.clientId();
        } catch (InvalidFieldException ex) {
            result.rejectValue(ex.getField(), ex.getErrorCode(), ex.getMessage());
            return prepareForm(membership, model);
        } catch (BusinessException ex) {
            result.reject("business", ex.getMessage());
            return prepareForm(membership, model);
        }
    }

    @GetMapping("/{id}/void")
    public String voidForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        PaymentView payment = paymentService.findById(id);
        if (payment.voided()) {
            redirect.addFlashAttribute("errorMessage", "El pago ya está anulado");
            return "redirect:/clients/" + payment.clientId();
        }
        if (payment.concept() == PaymentConcept.ENROLLMENT) {
            redirect.addFlashAttribute("errorMessage",
                    "La matrícula se anula junto con el pago de la membresía con el que se cobró");
            return "redirect:/clients/" + payment.clientId();
        }
        model.addAttribute("payment", payment);
        model.addAttribute("form", new VoidPaymentForm());
        return "payments/void";
    }

    @PostMapping("/{id}/void")
    public String voidPayment(@PathVariable Long id, @Valid @ModelAttribute("form") VoidPaymentForm form,
                              BindingResult result, Model model, Principal principal,
                              RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                PaymentService.VoidResult voidResult = paymentService.voidPayment(id, form.getReason(), principal.getName());
                PaymentView voided = voidResult.payment();
                redirect.addFlashAttribute("successMessage", "Pago de " + Money.format(voided.amount())
                        + " de " + voided.clientName() + " anulado"
                        + (voidResult.enrollmentAlsoVoided() ? ", junto con la matrícula cobrada con él" : "")
                        + ". La membresía queda pendiente de pago");
                return "redirect:/clients/" + voided.clientId();
            } catch (BusinessException ex) {
                result.reject("business", ex.getMessage());
            }
        }
        model.addAttribute("payment", paymentService.findById(id));
        return "payments/void";
    }

    private static String cannotPayReason(MembershipView membership) {
        if (membership.status() == com.neongym.entity.MembershipStatus.CANCELLED) {
            return "No se pueden registrar pagos en una membresía cancelada";
        }
        if (membership.appliedPrice().signum() == 0) {
            return "La membresía no tiene costo; no requiere pago";
        }
        if (membership.paidAmount().compareTo(membership.appliedPrice()) < 0) {
            return "La membresía tiene un pago parcial del modelo anterior: un administrador debe anularlo "
                    + "para registrar el pago completo";
        }
        return "La membresía ya tiene su pago registrado";
    }

    private String prepareForm(MembershipView membership, Model model) {
        model.addAttribute("membership", membership);
        model.addAttribute("charge", paymentService.chargeFor(membership.id()));
        model.addAttribute("minPaymentDate", paymentService.minPaymentDate());
        model.addAttribute("today", paymentService.today());
        return "payments/form";
    }
}
