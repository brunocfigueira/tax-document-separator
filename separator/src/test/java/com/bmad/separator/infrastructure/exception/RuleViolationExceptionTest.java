package com.bmad.separator.infrastructure.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuleViolationExceptionTest {

    @Test
    void shouldExposeMessage() {
        RuleViolationException exception = new RuleViolationException("violacao");
        assertEquals("violacao", exception.getMessage());
    }
}

