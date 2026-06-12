package com.bmad.separator.controller;

import com.bmad.separator.controller.dto.SeparationTotalizerResponse;
import com.bmad.separator.controller.dto.SeparationStatusResponse;
import com.bmad.separator.domain.enums.ProcessingStatus;
import com.bmad.separator.domain.service.SeparationCleanupService;
import com.bmad.separator.domain.service.SeparationTotalizerQueryService;
import com.bmad.separator.domain.service.SqsPublisherService;
import com.bmad.separator.domain.service.StatusService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SeparationController.class)
class SeparationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private StatusService statusService;

    @MockBean
    private SqsPublisherService sqsPublisherService;

    @MockBean
    private SeparationTotalizerQueryService totalizerQueryService;

    @MockBean
    private SeparationCleanupService separationCleanupService;

    @Test
    void shouldReturnAccepted() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(null);

        mockMvc.perform(post("/api/v1/separation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prefix\":\"AEDR02\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("Processo de separação iniciado"));
    }

    @Test
    void shouldRejectPostWhenStatusIsRunning() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.R);

        mockMvc.perform(post("/api/v1/separation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prefix\":\"AEDR02\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(StatusService.MSG_RUNNING_GLOBAL));

        verify(sqsPublisherService, never()).send(any());
    }

    @Test
    void shouldRejectPostWhenStatusIsAnalysis() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.A);

        mockMvc.perform(post("/api/v1/separation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prefix\":\"AEDR02\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(StatusService.MSG_RUNNING_GLOBAL));

        verify(sqsPublisherService, never()).send(any());
    }

    @Test
    void shouldReturnFriendlyMessageWhenPrefixIsRunning() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(true);
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.R);

        mockMvc.perform(get("/api/v1/separation/AEDR02/totalizers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Um processo de separação já foi iniciado, aguarde a finalização"));
    }

    @Test
    void shouldReturnFriendlyMessageWhenPrefixDoesNotExist() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
        when(statusService.getMainStatus("AEDR02")).thenReturn(null);

        mockMvc.perform(get("/api/v1/separation/AEDR02/totalizers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Não foi possivel encontrar registros na base de dados"));
    }

    @Test
    void shouldReturnTotalizersWhenPrefixIsDone() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.D);
        List<SeparationTotalizerResponse> content = List.of(
                new SeparationTotalizerResponse("AEDR02", "nfse", 10L, Instant.parse("2026-03-30T12:00:00Z"), null));
        when(totalizerQueryService.listByPrefix("AEDR02", 0, 20))
                .thenReturn(new PageImpl<>(content, PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/v1/separation/AEDR02/totalizers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].prefix").value("AEDR02"))
                .andExpect(jsonPath("$.content[0].xmlType").value("nfse"))
                .andExpect(jsonPath("$.content[0].total").value(10))
                .andExpect(jsonPath("$.content[0].id").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void shouldReturnRunningMessageFromMainStatusBranch() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.R);

        mockMvc.perform(get("/api/v1/separation/AEDR02/totalizers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Processo de separação em andamento"));
    }

    @Test
    void shouldReturnNotFoundWhenTotalizersPageIsEmpty() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.D);
        when(totalizerQueryService.listByPrefix("AEDR02", 0, 20))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(get("/api/v1/separation/AEDR02/totalizers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Não foi possivel encontrar registros na base de dados"));
    }

    @Test
    void shouldReturnStatusWithoutIdByPrefix() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
        when(statusService.getByPrefix("AEDR02")).thenReturn(
                new SeparationStatusResponse(
                        "AEDR02",
                        ProcessingStatus.D,
                        "Processo de separação finalizado",
                        10L,
                        2500L,
                        Instant.parse("2026-03-30T12:00:00Z"),
                        Instant.parse("2026-03-30T12:01:00Z"),
                        null
                )
        );

        mockMvc.perform(get("/api/v1/separation/AEDR02/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prefix").value("AEDR02"))
                .andExpect(jsonPath("$.status").value("D"))
                .andExpect(jsonPath("$.message").value("Processo de separação finalizado"))
                .andExpect(jsonPath("$.totalFiles").value(10))
                .andExpect(jsonPath("$.timeSpent").value(2500))
                .andExpect(jsonPath("$.inferenceStartedAt").isEmpty())
                .andExpect(jsonPath("$.id").doesNotExist());
    }

    @Test
    void shouldReturnMessageWhenStatusDoesNotExist() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
        when(statusService.getByPrefix("AEDR02")).thenReturn(null);

        mockMvc.perform(get("/api/v1/separation/AEDR02/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Não foi possivel encontrar registros na base de dados"));
    }

    @Test
    void shouldReturnRunningMessageForStatusWhenAnyPrefixIsRunning() throws Exception {
        when(statusService.hasRunningProcess("AEDR02")).thenReturn(true);

        mockMvc.perform(get("/api/v1/separation/AEDR02/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Um processo de separação já foi iniciado, aguarde a finalização"));
    }

    @Test
    void shouldDeletePrefixDataWhenStatusIsDone() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.D);

        mockMvc.perform(delete("/api/v1/separation/AEDR02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Dados do prefixo removidos com sucesso"));

        verify(separationCleanupService, times(1)).deleteAllDataByPrefix("AEDR02");
    }

    @Test
    void shouldReturnConflictWhenDeletingAnalysisPrefix() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.A);

        mockMvc.perform(delete("/api/v1/separation/AEDR02"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(StatusService.MSG_RUNNING_GLOBAL));

        verify(separationCleanupService, never()).deleteAllDataByPrefix("AEDR02");
    }

    @Test
    void shouldDeletePrefixDataWhenStatusIsError() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.E);

        mockMvc.perform(delete("/api/v1/separation/AEDR02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Dados do prefixo removidos com sucesso"));

        verify(separationCleanupService, times(1)).deleteAllDataByPrefix("AEDR02");
    }

    @Test
    void shouldDeletePrefixDataWhenStatusNotFound() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(null);

        mockMvc.perform(delete("/api/v1/separation/AEDR02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Dados do prefixo removidos com sucesso"));

        verify(separationCleanupService, times(1)).deleteAllDataByPrefix("AEDR02");
    }

    @Test
    void shouldReturnConflictWhenDeletingRunningPrefix() throws Exception {
        when(statusService.getMainStatus("AEDR02")).thenReturn(ProcessingStatus.R);

        mockMvc.perform(delete("/api/v1/separation/AEDR02"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(StatusService.MSG_RUNNING_GLOBAL));

        verify(separationCleanupService, never()).deleteAllDataByPrefix("AEDR02");
    }
}

