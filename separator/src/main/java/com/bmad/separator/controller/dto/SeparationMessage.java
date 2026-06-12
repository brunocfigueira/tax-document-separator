package com.bmad.separator.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Mensagem SQS — trigger de processamento de separação.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SeparationMessage {

    /** Prefixo a processar. */
    private String prefix;
}

