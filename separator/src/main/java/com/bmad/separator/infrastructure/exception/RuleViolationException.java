package com.bmad.separator.infrastructure.exception;

/**
 * Exceção para violação de regra de negócio.
 *
 * Lançada quando validação de lógica falha (ex: threshold, estado inválido).
 * Mapeada a 400 Bad Request por HandleErrorsException.
 */
public class RuleViolationException extends RuntimeException {
    /**
     * Cria exceção com mensagem descritiva.
     *
     * @param message descrição da violação
     */
    public RuleViolationException(String message) {
        super(message);
    }
}

