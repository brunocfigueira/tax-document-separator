package com.bmad.separator.infrastructure.exception;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ErrorsResponseTest {

    @Test
    void shouldBuildInvalidArgumentsResponse() {
        List<String> errors = List.of("a", "b");

        Map<String, Object> response = ErrorsResponse.invalidArguments(errors);

        assertEquals("Argumentos inválidos", response.get("message"));
        assertEquals(errors, response.get("errors"));
    }

    @Test
    void shouldBuildRuleViolationResponse() {
        Map<String, String> response = ErrorsResponse.ruleViolation("erro");

        assertEquals("erro", response.get("message"));
    }
}

