package com.neongym.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Valida que dos propiedades de un formulario tengan el mismo valor
 * (p. ej. contraseña y confirmación). El error se asocia al campo {@link #second()}.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FieldsMatchValidator.class)
public @interface FieldsMatch {

    String first();

    String second();

    String message() default "Los valores no coinciden";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
