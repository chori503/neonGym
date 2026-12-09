package com.neongym.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.entity.DocumentType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Validación del documento según su tipo (DUI ficticios con dígito verificador calculado). */
class DocumentNumbersTest {

    @ParameterizedTest
    @ValueSource(strings = {"12345678-4", "00000001-8", "87654321-0", "123456784", " 12345678-4 "})
    void acceptsDuiWithCorrectCheckDigit(String dui) {
        assertThat(DocumentNumbers.isValid(DocumentType.DUI, dui)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345678-5", "00000001-9", "87654321-1"})
    void rejectsDuiWithWrongCheckDigit(String dui) {
        assertThat(DocumentNumbers.isValid(DocumentType.DUI, dui)).isFalse();
        assertThat(DocumentNumbers.errorMessage(DocumentType.DUI, dui)).contains("dígito verificador");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234567A-4", "ABCDEFGH-I", "1234-5678-9", "1234567-4", "123456789-0", "12345678_4",
            "12 345678-4", "A1234567"})
    void rejectsDuiWithLettersSymbolsOrWrongLength(String dui) {
        assertThat(DocumentNumbers.isValid(DocumentType.DUI, dui)).isFalse();
        assertThat(DocumentNumbers.errorMessage(DocumentType.DUI, dui)).contains("8 dígitos");
    }

    @ParameterizedTest
    @ValueSource(strings = {"A1234567", "C0012345", "pa998877", "123456", "ABCDEFGHIJ1234567890"})
    void acceptsPassportsAndResidentCards(String document) {
        assertThat(DocumentNumbers.isValid(DocumentType.PASSPORT, document)).isTrue();
        assertThat(DocumentNumbers.isValid(DocumentType.RESIDENT_CARD, document)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "A1234", "PAS-998877", "A12 34567", "A1234567!", "ÑANDÚ12345",
            "ABCDEFGHIJ12345678901"})
    void rejectsMalformedForeignDocuments(String document) {
        assertThat(DocumentNumbers.isValid(DocumentType.PASSPORT, document)).isFalse();
    }

    @Test
    void normalizesAccordingToType() {
        assertThat(DocumentNumbers.normalize(DocumentType.PASSPORT, " a1234567 ")).isEqualTo("A1234567");
        assertThat(DocumentNumbers.normalize(DocumentType.DUI, "123456784")).isEqualTo("12345678-4");
        assertThat(DocumentNumbers.normalize(DocumentType.DUI, null)).isNull();
        assertThat(DocumentNumbers.isValid(null, "12345678-4")).isFalse();
    }
}
