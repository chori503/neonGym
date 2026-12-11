package com.neongym.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Autenticación por formulario con sesión HTTP y protección CSRF (activa por defecto).
 * Las reglas de acceso por rol se definen aquí, en un solo lugar.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // Las páginas de error deben poder mostrarse a cualquiera
                .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                .requestMatchers("/login", "/error", "/css/**", "/js/**", "/webjars/**", "/favicon.ico").permitAll()
                .requestMatchers("/users/**").hasRole("ADMIN")
                // Planes: todos los usuarios consultan el listado; solo ADMIN crea, edita o cambia el estado
                .requestMatchers(HttpMethod.GET, "/plans").authenticated()
                .requestMatchers("/plans/**").hasRole("ADMIN")
                // Cancelar una membresía (corrección administrativa) es exclusivo de ADMIN
                .requestMatchers(HttpMethod.POST, "/memberships/*/cancel").hasRole("ADMIN")
                // Anular un pago es exclusivo de ADMIN (formulario y acción)
                .requestMatchers("/payments/*/void").hasRole("ADMIN")
                // Configuración del sistema (monto de la matrícula)
                .requestMatchers("/settings/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .formLogin(form -> form
                .loginPage("/login")
                .defaultSuccessUrl("/", true)
                .failureUrl("/login?error")
                .permitAll())
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID"))
            .sessionManagement(session -> session
                // Nuevo id de sesión al iniciar sesión (previene fijación de sesión)
                .sessionFixation(fixation -> fixation.changeSessionId()));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
