package com.neongym.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida el número de documento según el tipo seleccionado (validación de clase, porque depende de
 * dos campos). El error se asocia al campo del número. Un número vacío se deja a @NotBlank.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidDocumentValidator.class)
public @interface ValidDocument {

    String typeField() default "documentType";

    String numberField() default "documentNumber";

    String message() default "Documento no válido";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
