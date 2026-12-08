package com.neongym.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Documento de identidad válido según {@link DocumentNumbers}. Un valor vacío se deja a @NotBlank. */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidDocumentValidator.class)
public @interface ValidDocument {

    String message() default "Documento no válido. DUI: 12345678-9 (con dígito verificador correcto); "
            + "otros documentos: 5 a 20 letras o números";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
