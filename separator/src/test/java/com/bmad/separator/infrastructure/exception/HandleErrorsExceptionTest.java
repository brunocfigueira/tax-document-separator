package com.bmad.separator.infrastructure.exception;

import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.core.MethodParameter;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HandleErrorsExceptionTest {

    private final HandleErrorsException handler = new HandleErrorsException();

    @Test
    void shouldHandleRuleViolationAsBadRequest() {
        ResponseEntity<Object> response = handler.error400BadRequest(new RuleViolationException("regra"));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, String> body = (Map<String, String>) response.getBody();
        assertEquals("regra", body.get("message"));
    }

    @Test
    void shouldHandleEntityNotFound() {
        ResponseEntity<Object> response = handler.error404NotFound();
        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void shouldHandleIllegalStateAsConflict() {
        ResponseEntity<Object> response = handler.error409Conflict(new IllegalStateException("conflito"));
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, String> body = (Map<String, String>) response.getBody();
        assertEquals("conflito", body.get("message"));
    }

    @Test
    void shouldHandleValidationErrors() throws Exception {
        Method method = DummyController.class.getDeclaredMethod("handle", String.class);
        MethodParameter parameter = new MethodParameter(method, 0);
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "prefix", "obrigatorio"));
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, binding);

        ResponseEntity<Object> response = handler.error400BadRequest(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertEquals("Argumentos inválidos", body.get("message"));
    }

    private static class DummyController {
        @SuppressWarnings("unused")
        public void handle(String prefix) {
        }
    }
}

