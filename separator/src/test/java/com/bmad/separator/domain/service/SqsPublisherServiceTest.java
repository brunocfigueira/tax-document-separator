package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.SeparationMessage;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SqsPublisherServiceTest {

    @Test
    void shouldSendMessageToQueue() {
        SqsTemplate sqsTemplate = mock(SqsTemplate.class);
        SqsPublisherService service = new SqsPublisherService(sqsTemplate, "queue");
        SeparationMessage message = new SeparationMessage("P1");

        service.send(message);

        verify(sqsTemplate).send("queue", message);
    }
}
