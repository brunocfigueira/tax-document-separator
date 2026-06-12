package com.bmad.separator.controller;

import com.bmad.separator.controller.dto.NfseInferenceConfigResponse;
import com.bmad.separator.domain.service.NfseInferenceConfigService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NfseInferenceConfigControllerTest {

    private MockMvc mockMvc;
    private NfseInferenceConfigService configService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        configService = mock(NfseInferenceConfigService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new NfseInferenceConfigController(configService))
                .build();
    }

    // AC-06-01: GET /config → 200 com confidenceThreshold
    @Test
    void shouldReturn200WithConfigOnGet() throws Exception {
        when(configService.getConfig())
                .thenReturn(new NfseInferenceConfigResponse(0.70, true, Instant.parse("2026-05-01T00:00:00Z")));

        mockMvc.perform(get("/api/v1/nfse-inference/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confidenceThreshold").value(0.70))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    // AC-06-02: PUT /config com threshold fora [0,1] → 400
    @Test
    void shouldReturn400WhenThresholdAboveOne() throws Exception {
        String body = "{\"confidenceThreshold\": 1.1}";

        mockMvc.perform(put("/api/v1/nfse-inference/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn400WhenThresholdBelowZero() throws Exception {
        String body = "{\"confidenceThreshold\": -0.1}";

        mockMvc.perform(put("/api/v1/nfse-inference/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn400WhenThresholdIsNull() throws Exception {
        String body = "{}";

        mockMvc.perform(put("/api/v1/nfse-inference/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn200WhenThresholdIsValid() throws Exception {
        when(configService.update(0.85))
                .thenReturn(new NfseInferenceConfigResponse(0.85, true, Instant.now()));

        String body = "{\"confidenceThreshold\": 0.85}";

        mockMvc.perform(put("/api/v1/nfse-inference/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confidenceThreshold").value(0.85));

        verify(configService).update(0.85);
    }
}
