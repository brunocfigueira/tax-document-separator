package com.bmad.separator.listener;

import com.bmad.separator.controller.dto.SeparationMessage;
import com.bmad.separator.domain.service.SeparationService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class SeparationListenerTest {

    @Test
    void shouldDelegateMessageToService() {
        SeparationService service = mock(SeparationService.class);
        SeparationListener listener = new SeparationListener(service);
        SeparationMessage message = new SeparationMessage("P1");

        listener.onMessage(message);

        verify(service, times(1)).process(message);
    }
}

