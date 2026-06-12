package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.SeparationStatusResponse;
import com.bmad.separator.domain.enums.ProcessingStatus;
import com.bmad.separator.domain.model.NfseInferenceResult;
import com.bmad.separator.domain.model.SeparationStatus;
import com.bmad.separator.domain.repository.NfseInferenceResultRepository;
import com.bmad.separator.domain.repository.SeparationStatusRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StatusServiceTest {

    private SeparationStatusRepository repository;
    private NfseInferenceResultRepository inferenceResultRepository;
    private StatusService service;

    @BeforeEach
    void setUp() {
        repository = mock(SeparationStatusRepository.class);
        inferenceResultRepository = mock(NfseInferenceResultRepository.class);
        service = new StatusService(repository, inferenceResultRepository);
    }

    @Test
    void shouldThrowWhenPrefixIsRunning() {
        when(repository.existsByPrefixAndStatus("P1", ProcessingStatus.R)).thenReturn(true);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> service.validatePrefix("P1"));
        assertEquals(StatusService.MSG_RUNNING_GLOBAL, ex.getMessage());
    }

    @Test
    void shouldCreateRunningStatus() {
        service.createRunning("P1");

        verify(inferenceResultRepository).deleteByPrefix("P1");
        verify(repository).deleteByPrefix("P1");
        ArgumentCaptor<SeparationStatus> captor = ArgumentCaptor.forClass(SeparationStatus.class);
        verify(repository).saveAndFlush(captor.capture());
        SeparationStatus saved = captor.getValue();
        assertEquals("P1", saved.getPrefix());
        assertEquals(ProcessingStatus.R, saved.getStatus());
        assertEquals("Processo de separação em andamento", saved.getMessage());
        assertEquals(0L, saved.getTotalFiles());
        assertEquals(0L, saved.getTimeSpent());
        assertNotNull(saved.getCreatedAt());
        assertNull(saved.getUpdatedAt());
    }

    @Test
    void shouldMarkDone() {
        SeparationStatus existing = new SeparationStatus();
        existing.setPrefix("P1");
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.of(existing));

        service.markDone("P1", 10, 500);

        verify(repository).saveAndFlush(existing);
        assertEquals(ProcessingStatus.D, existing.getStatus());
        assertEquals("Processo de separação finalizado", existing.getMessage());
        assertEquals(10L, existing.getTotalFiles());
        assertEquals(500L, existing.getTimeSpent());
        assertNotNull(existing.getUpdatedAt());
    }

    @Test
    void shouldThrowWhenMarkDoneWithoutStatus() {
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.markDone("P1", 1, 1));
    }

    @Test
    void shouldThrowWhenMarkErrorWithoutStatus() {
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.markError("P1", "erro", 1, 1));
    }

    @Test
    void shouldThrowWhenMarkNoFilesWithoutStatus() {
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.markNoFilesFound("P1", 1));
    }

    @Test
    void shouldMarkErrorAndNoFilesFoundAndDeleteByPrefix() {
        SeparationStatus existing = new SeparationStatus();
        existing.setPrefix("P1");
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.of(existing));

        service.markError("P1", "erro", 20, 1000);
        assertEquals(ProcessingStatus.E, existing.getStatus());
        assertEquals(20L, existing.getTotalFiles());
        assertEquals(1000L, existing.getTimeSpent());

        service.markNoFilesFound("P1", 123);
        assertEquals("Não foi possivel encontrar arquivos na pasta P1/files", existing.getMessage());
        assertEquals(0L, existing.getTotalFiles());
        assertEquals(123L, existing.getTimeSpent());

        service.deleteByPrefix("P1");
        verify(repository).deleteByPrefix("P1");
        verify(repository, times(2)).saveAndFlush(existing);
    }

    @Test
    void shouldReturnMainStatusAndDtoByPrefix() {
        SeparationStatus existing = new SeparationStatus();
        existing.setPrefix("P1");
        existing.setStatus(ProcessingStatus.D);
        existing.setMessage("ok");
        existing.setTotalFiles(3);
        existing.setTimeSpent(44);
        existing.setCreatedAt(Instant.parse("2026-03-30T12:00:00Z"));
        existing.setUpdatedAt(Instant.parse("2026-03-30T12:01:00Z"));
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.of(existing));
        when(repository.findFirstByPrefix("P2")).thenReturn(Optional.empty());

        assertEquals(ProcessingStatus.D, service.getMainStatus("P1"));
        assertNull(service.getMainStatus("P2"));

        SeparationStatusResponse response = service.getByPrefix("P1");
        assertNotNull(response);
        assertEquals("P1", response.prefix());
        assertEquals(3L, response.totalFiles());
        assertEquals(44L, response.timeSpent());
        assertNull(service.getByPrefix("P2"));
    }

    @Test
    void shouldReturnRunningProcessFlag() {
        when(repository.existsByPrefixAndStatus("P1", ProcessingStatus.R)).thenReturn(true);
        when(repository.existsByPrefixAndStatus("P2", ProcessingStatus.R)).thenReturn(false);

        assertTrue(service.hasRunningProcess("P1"));
        assertFalse(service.hasRunningProcess("P2"));
    }

    // AC-05-01: setAnalysis com lista vazia → nenhuma escrita no banco
    @Test
    void setAnalysisShouldDoNothingWhenFileKeysEmpty() {
        service.setAnalysis("P1", List.of(), 0L, 0L);

        verify(repository, never()).findFirstByPrefix("P1");
        verify(repository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
        verify(inferenceResultRepository, never()).saveAll(anyList());
    }

    @Test
    void setAnalysisShouldTransitionToAnalysisAndSeedCandidates() {
        SeparationStatus existing = new SeparationStatus();
        existing.setPrefix("P1");
        existing.setStatus(ProcessingStatus.D);
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.of(existing));

        service.setAnalysis("P1", List.of("P1/files/unknown/a.xml", "P1/files/unknown/b.xml"), 10L, 500L);

        assertEquals(ProcessingStatus.A, existing.getStatus());
        assertEquals(10L, existing.getTotalFiles());
        assertEquals(500L, existing.getTimeSpent());
        assertEquals("Analise NFS-e em andamento", existing.getMessage());
        assertNotNull(existing.getUpdatedAt());
        assertNotNull(existing.getInferenceStartedAt());
        verify(repository).saveAndFlush(existing);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<NfseInferenceResult>> captor = ArgumentCaptor.forClass(List.class);
        verify(inferenceResultRepository).saveAll(captor.capture());
        List<NfseInferenceResult> saved = captor.getValue();
        assertEquals(2, saved.size());
        assertEquals("P1/files/unknown/a.xml", saved.get(0).getFileKey());
        assertEquals("UNKNOWN", saved.get(0).getOriginalType());
        assertNotNull(saved.get(0).getCreatedAt());
    }

    @Test
    void setAnalysisShouldThrowWhenStatusNotFound() {
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class,
                () -> service.setAnalysis("P1", List.of("key1"), 1L, 100L));
    }

    @Test
    void touchAnalysisShouldUpdateUpdatedAtWhenStatusIsA() {
        SeparationStatus existing = new SeparationStatus();
        existing.setPrefix("P1");
        existing.setStatus(ProcessingStatus.A);
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.of(existing));

        service.touchAnalysis("P1");

        verify(repository).save(existing);
        assertNotNull(existing.getUpdatedAt());
    }

    @Test
    void touchAnalysisShouldDoNothingWhenStatusIsNotA() {
        SeparationStatus existing = new SeparationStatus();
        existing.setPrefix("P1");
        existing.setStatus(ProcessingStatus.D);
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.of(existing));

        service.touchAnalysis("P1");

        verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void touchAnalysisShouldDoNothingWhenPrefixNotFound() {
        when(repository.findFirstByPrefix("P1")).thenReturn(Optional.empty());

        service.touchAnalysis("P1");

        verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void findPrefixesInAnalysisShouldDelegateToRepository() {
        SeparationStatus s = new SeparationStatus();
        s.setPrefix("P1");
        s.setStatus(ProcessingStatus.A);
        when(repository.findByStatus(ProcessingStatus.A)).thenReturn(List.of(s));

        List<SeparationStatus> result = service.findPrefixesInAnalysis();

        assertEquals(1, result.size());
        assertEquals("P1", result.get(0).getPrefix());
        verify(repository).findByStatus(ProcessingStatus.A);
    }
}
