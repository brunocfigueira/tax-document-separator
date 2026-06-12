package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.SeparationMessage;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Publisher de mensagens SQS para fila de processamento.
 *
 * Envia SeparationMessage (prefixo) para trigger assíncrono de SeparationService.process().
 */
@Service
public class SqsPublisherService {

    private final SqsTemplate sqsTemplate;
    private final String queueName;

    public SqsPublisherService(
            SqsTemplate sqsTemplate,
            @Value("${app.sqs.queue-name}") String queueName
    ) {
        this.sqsTemplate = sqsTemplate;
        this.queueName = queueName;
    }

    /**
     * Publica mensagem de separação na fila SQS.
     *
     * @param message SeparationMessage com prefixo a processar
     */
    public void send(SeparationMessage message) {
        sqsTemplate.send(queueName, message);
    }
}

