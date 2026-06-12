package com.bmad.separator.controller;

import com.bmad.separator.controller.dto.NfseLayoutDefinitionRequest;
import com.bmad.separator.controller.dto.NfseLayoutDefinitionResponse;
import com.bmad.separator.controller.dto.NfseLayoutToggleResponse;
import com.bmad.separator.domain.service.NfseInferenceCatalogService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NfseLayoutCatalogControllerTest {

    private MockMvc mockMvc;
    private NfseInferenceCatalogService catalogService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final NfseLayoutDefinitionResponse SAMPLE_RESPONSE = new NfseLayoutDefinitionResponse(
            1L, "ABRASF 2.0",
            List.of("http://www.abrasf.org.br/nfse.xsd"),
            List.of("CompNfse"), List.of("Competencia"), List.of("Discriminacao"),
            List.of("NfseCancelamento"), 0.75, true,
            Instant.parse("2026-01-01T00:00:00Z"), null
    );

    @BeforeEach
    void setUp() {
        catalogService = mock(NfseInferenceCatalogService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new NfseLayoutCatalogController(catalogService))
                .build();
    }

    // AC-06-03: GET /layouts → 200 com array JSON
    @Test
    void shouldReturn200WithLayoutListOnGet() throws Exception {
        when(catalogService.findAll()).thenReturn(List.of(SAMPLE_RESPONSE));

        mockMvc.perform(get("/api/v1/nfse-inference/layouts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("ABRASF 2.0"))
                .andExpect(jsonPath("$[0].enabled").value(true));
    }

    // AC-06-04: POST /layouts → 201 + Location header
    @Test
    void shouldReturn201WithLocationOnPost() throws Exception {
        when(catalogService.create(any())).thenReturn(SAMPLE_RESPONSE);

        String body = objectMapper.writeValueAsString(validRequest());

        mockMvc.perform(post("/api/v1/nfse-inference/layouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/1")))
                .andExpect(jsonPath("$.id").value(1));
    }

    // AC-06-05: POST /layouts com nome em branco → 400
    @Test
    void shouldReturn400WhenNameIsBlankOnPost() throws Exception {
        String body = "{\"name\": \"\"}";

        mockMvc.perform(post("/api/v1/nfse-inference/layouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn400WhenNameIsNullOnPost() throws Exception {
        String body = "{}";

        mockMvc.perform(post("/api/v1/nfse-inference/layouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    // AC-06-06: PUT /layouts/{id} não encontrado → 404
    @Test
    void shouldReturn404WhenLayoutNotFoundOnPut() throws Exception {
        when(catalogService.update(eq(99L), any())).thenReturn(Optional.empty());

        String body = objectMapper.writeValueAsString(validRequest());

        mockMvc.perform(put("/api/v1/nfse-inference/layouts/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturn200WhenLayoutFoundOnPut() throws Exception {
        when(catalogService.update(eq(1L), any())).thenReturn(Optional.of(SAMPLE_RESPONSE));

        String body = objectMapper.writeValueAsString(validRequest());

        mockMvc.perform(put("/api/v1/nfse-inference/layouts/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ABRASF 2.0"));
    }

    // AC-06-07: PATCH /{id}/toggle → 200 com novo valor enabled
    @Test
    void shouldReturn200WithToggledEnabledOnPatch() throws Exception {
        NfseLayoutToggleResponse toggleResponse = new NfseLayoutToggleResponse(1L, "ABRASF 2.0", false);
        when(catalogService.toggle(1L)).thenReturn(Optional.of(toggleResponse));

        mockMvc.perform(patch("/api/v1/nfse-inference/layouts/1/toggle"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.enabled").value(false));
    }

    // AC-06-08: toggle chama evictCache()
    @Test
    void shouldCallEvictCacheAfterToggle() throws Exception {
        NfseLayoutToggleResponse toggleResponse = new NfseLayoutToggleResponse(1L, "ABRASF 2.0", false);
        when(catalogService.toggle(1L)).thenReturn(Optional.of(toggleResponse));

        mockMvc.perform(patch("/api/v1/nfse-inference/layouts/1/toggle"))
                .andExpect(status().isOk());

        verify(catalogService).evictCache();
    }

    @Test
    void shouldReturn404WhenLayoutNotFoundOnToggle() throws Exception {
        when(catalogService.toggle(99L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/api/v1/nfse-inference/layouts/99/toggle"))
                .andExpect(status().isNotFound());
    }

    private NfseLayoutDefinitionRequest validRequest() {
        NfseLayoutDefinitionRequest req = new NfseLayoutDefinitionRequest();
        req.setName("ABRASF 2.0");
        return req;
    }
}
