package com.bmad.separator.infrastructure.exception;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Advice global de tratamento de exceções.
 *
 * Mapeia exceções a respostas HTTP com ErrorsResponse formatada.
 * Lida com: validação (400), regra de negócio (400), not found (404), estado inválido (409).
 */
@RestControllerAdvice
public class HandleErrorsException {
    /**
     * Record de campo + mensagem (para resposta de validação).
     */
    private record FieldErrorsValidation(String field, String message) {
        public FieldErrorsValidation(FieldError error) {
            this(error.getField(), error.getDefaultMessage());
        }
    }

    /**
     * Handler para validação de argumento (ex: @Valid falhou).
     *
     * @param ex exceção de validação
     * @return 400 com lista de erros de campo
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> error400BadRequest(MethodArgumentNotValidException ex) {
        var errorList = ex.getFieldErrors().stream().map(FieldErrorsValidation::new).toList();
        return ResponseEntity.badRequest().body(ErrorsResponse.invalidArguments(errorList));
    }

    /**
     * Handler para violação de regra de negócio.
     *
     * @param ex exceção customizada
     * @return 400 com mensagem
     */
    @ExceptionHandler(RuleViolationException.class)
    public ResponseEntity<Object> error400BadRequest(RuleViolationException ex) {
        return ResponseEntity.badRequest().body(ErrorsResponse.ruleViolation(ex.getMessage()));
    }

    /**
     * Handler para recurso não encontrado.
     *
     * @return 404 sem corpo
     */
    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Object> error404NotFound() {
        return ResponseEntity.notFound().build();
    }

    /**
     * Handler para estado inválido (ex: processamento em andamento).
     *
     * @param ex exceção de estado
     * @return 409 com mensagem
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Object> error409Conflict(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorsResponse.ruleViolation(ex.getMessage()));
    }
}

