package com.neongym.controller;

import com.neongym.dto.PasswordResetForm;
import com.neongym.dto.UserCreateForm;
import com.neongym.dto.UserSummary;
import com.neongym.dto.UserUpdateForm;
import com.neongym.entity.Role;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.service.UserService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Gestión de usuarios del sistema. Acceso exclusivo de ADMIN (ver SecurityConfig). */
@Controller
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** El nombre completo se recorta antes de validar (las contraseñas NO se modifican). */
    @InitBinder
    void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, "fullName", new StringTrimmerEditor(true));
    }

    @ModelAttribute("roles")
    public Role[] roles() {
        return Role.values();
    }

    @GetMapping
    public String list(@RequestParam(required = false) String q, Model model) {
        model.addAttribute("users", userService.search(q));
        model.addAttribute("q", q);
        return "users/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        UserCreateForm form = new UserCreateForm();
        form.setRole(Role.EMPLOYEE);
        model.addAttribute("form", form);
        return "users/new";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") UserCreateForm form, BindingResult result,
                         RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return "users/new";
        }
        try {
            UserSummary created = userService.create(form);
            redirect.addFlashAttribute("successMessage", "Usuario «" + created.username() + "» creado correctamente");
            return "redirect:/users";
        } catch (DuplicateResourceException ex) {
            result.rejectValue(ex.getField(), "duplicate", ex.getMessage());
            return "users/new";
        }
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        UserSummary user = userService.findById(id);
        model.addAttribute("user", user);
        model.addAttribute("form", new UserUpdateForm(user.fullName(), user.role()));
        model.addAttribute("passwordForm", new PasswordResetForm());
        return "users/edit";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") UserUpdateForm form,
                         BindingResult result, Model model, Principal principal, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            model.addAttribute("user", userService.findById(id));
            model.addAttribute("passwordForm", new PasswordResetForm());
            return "users/edit";
        }
        userService.update(id, form, principal.getName());
        redirect.addFlashAttribute("successMessage", "Usuario actualizado correctamente");
        return "redirect:/users";
    }

    @PostMapping("/{id}/password")
    public String resetPassword(@PathVariable Long id,
                                @Valid @ModelAttribute("passwordForm") PasswordResetForm passwordForm,
                                BindingResult result, Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            UserSummary user = userService.findById(id);
            model.addAttribute("user", user);
            model.addAttribute("form", new UserUpdateForm(user.fullName(), user.role()));
            return "users/edit";
        }
        userService.resetPassword(id, passwordForm);
        redirect.addFlashAttribute("successMessage", "Contraseña restablecida correctamente");
        return "redirect:/users";
    }

    @PostMapping("/{id}/activate")
    public String activate(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        userService.setActive(id, true, principal.getName());
        redirect.addFlashAttribute("successMessage", "Usuario activado");
        return "redirect:/users";
    }

    @PostMapping("/{id}/deactivate")
    public String deactivate(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        userService.setActive(id, false, principal.getName());
        redirect.addFlashAttribute("successMessage", "Usuario desactivado");
        return "redirect:/users";
    }
}
