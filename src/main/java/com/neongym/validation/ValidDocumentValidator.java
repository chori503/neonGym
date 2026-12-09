package com.neongym.validation;

import com.neongym.entity.DocumentType;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.BeanWrapperImpl;

public class ValidDocumentValidator implements ConstraintValidator<ValidDocument, Object> {

    private String typeField;
    private String numberField;

    @Override
    public void initialize(ValidDocument annotation) {
        this.typeField = annotation.typeField();
        this.numberField = annotation.numberField();
    }

    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        BeanWrapperImpl wrapper = new BeanWrapperImpl(value);
        DocumentType type = (DocumentType) wrapper.getPropertyValue(typeField);
        String number = (String) wrapper.getPropertyValue(numberField);
        if (type == null || number == null || number.isBlank() || DocumentNumbers.isValid(type, number)) {
            return true; // los vacíos los informan @NotNull / @NotBlank
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(DocumentNumbers.errorMessage(type, number))
                .addPropertyNode(numberField)
                .addConstraintViolation();
        return false;
    }
}
