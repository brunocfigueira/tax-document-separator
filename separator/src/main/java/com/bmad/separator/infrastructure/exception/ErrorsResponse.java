package com.bmad.separator.infrastructure.exception;

import java.util.List;
import java.util.Map;

/**
 * Factory de respostas de erro padronizadas.
 *
 * Métodos estáticos para erros de validação e violação de regra.
 */
public final class ErrorsResponse {

    private ErrorsResponse() {
    }

    /**
     * Cria resposta de argumentos inválidos (validação de campo).
     *
     * @param errors lista de FieldErrorsValidation
     * @return map com message + errors list
     */
    public static Map<String, Object> invalidArguments(List<?> errors) {
        return Map.of("message", "Argumentos inválidos", "errors", errors);
    }

    /**
     * Cria resposta de violação de regra de negócio.
     *
     * @param message descrição do erro
     * @return map com message
     */
    public static Map<String, String> ruleViolation(String message) {
        return Map.of("message", message);
    }
}

