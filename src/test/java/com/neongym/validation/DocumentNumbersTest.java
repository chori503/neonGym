package com.neongym.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Validación de documentos de identidad (DUI ficticios con dígito verificador calculado). */
class DocumentNumbersTest {

    @ParameterizedTest
    @ValueSource(strings = {"12345678-4", "00000001-8", "87654321-0", "123456784", " 12345678-4 "})
    void acceptsDuiWithCorrectCheckDigit(String dui) {
        assertThat(DocumentNumbers.isValid(dui)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345678-5", "00000001-9", "87654321-1"})
    void rejectsDuiWithWrongCheckDigit(String dui) {
        assertThat(DocumentNumbers.isValid(dui)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"A1234567", "PAS-998877", "c0012345"})
    void acceptsOtherDocuments(String document) {
        assertThat(DocumentNumbers.isValid(document)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "AB1", "12#45678", "-ABCDE", "ABCDE-", "123456789012345678901"})
    void rejectsMalformedDocuments(String document) {
        assertThat(DocumentNumbers.isValid(document)).isFalse();
    }

    @Test
    void normalizesCaseSpacesAndMissingDuiDash() {
        assertThat(DocumentNumbers.normalize(" pas-998877 ")).isEqualTo("PAS-998877");
        assertThat(DocumentNumbers.normalize("123456784")).isEqualTo("12345678-4");
        assertThat(DocumentNumbers.normalize(null)).isNull();
    }
}
