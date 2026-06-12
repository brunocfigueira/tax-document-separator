package com.bmad.separator.listener;

import com.bmad.separator.controller.dto.SeparationMessage;
import com.bmad.separator.domain.service.SeparationService;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Listener de mensagens SQS — trigger assíncrono de separação.
 *
 * Consome SeparationMessage da fila e dispara SeparationService.process().
 */
@Component
@RequiredArgsConstructor
public class SeparationListener {

    private final SeparationService separationService;

    /**
     * Handler de mensagem SQS — processa prefixo de separação.
     *
     * Executado assinamente com pool configurável (max-concurrent-messages, poll-timeout).
     *
     * @param message SeparationMessage com prefixo a processar
     */
    @SqsListener(
            value = "${app.sqs.queue-name}",
            maxConcurrentMessages = "${app.sqs.listener.max-concurrent-messages:32}",
            maxMessagesPerPoll = "${app.sqs.listener.max-messages-per-poll:10}",
            pollTimeoutSeconds = "${app.sqs.listener.poll-timeout-seconds:20}"
    )
    public void onMessage(SeparationMessage message) {
        separationService.process(message);
    }
}

