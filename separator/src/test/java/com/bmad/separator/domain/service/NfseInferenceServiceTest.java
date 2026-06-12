package com.bmad.separator.domain.service;

import com.bmad.separator.domain.model.NfseInferenceConfig;
import com.bmad.separator.domain.model.NfseInferenceResult;
import com.bmad.separator.domain.model.NfseLayoutDefinition;
import com.bmad.separator.domain.model.SeparationStatus;
import com.bmad.separator.domain.processing.LayoutScoreResult;
import com.bmad.separator.domain.processing.TagScorerEngine;
import com.bmad.separator.domain.repository.NfseInferenceConfigRepository;
import com.bmad.separator.domain.repository.NfseInferenceResultRepository;
import com.bmad.separator.infrastructure.config.NfseInferenceProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NfseInferenceServiceTest {

    private NfseInferenceResultRepository resultRepository;
    private NfseInferenceConfigRepository configRepository;
    private NfseInferenceCatalogService catalogService;
    private TagScorerEngine scorerEngine;
    private S3Service s3Service;
    private StatusService statusService;
    private TotalizerService totalizerService;
    private NfseInferenceProperties properties;
    private ExecutorService executor;
    private NfseInferenceService service;

    @BeforeEach
    void setUp() {
        resultRepository = mock(NfseInferenceResultRepository.class);
        configRepository = mock(NfseInferenceConfigRepository.class);
        catalogService = mock(NfseInferenceCatalogService.class);
        scorerEngine = mock(TagScorerEngine.class);
        s3Service = mock(S3Service.class);
        statusService = mock(StatusService.class);
        totalizerService = mock(TotalizerService.class);
        properties = new NfseInferenceProperties();
        executor = Executors.newSingleThreadExecutor();

        service = new NfseInferenceService(
                resultRepository, configRepository, catalogService,
                scorerEngine, s3Service, statusService, totalizerService, properties,
                executor, 32
        );
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void shouldDoNothingWhenNoPrefixesInAnalysis() {
        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of());

        service.processInferenceCycle();

        verify(configRepository, never()).findFirstByEnabledTrue();
    }

    @Test
    void shouldSkipWhenConfigDisabled() {
        SeparationStatus sep = buildStatus("P1", 0);
        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.empty());

        service.processInferenceCycle();

        verify(resultRepository, never()).findByPrefixAndFinalTypeIsNull(any(), any());
    }

    // AC-05-04: prefix stuck > 30 min → markError with [NFSE-INFERENCE] timeout
    @Test
    void shouldMarkErrorWhenPrefixIsStuck() {
        SeparationStatus sep = buildStatus("P1", 60); // 60 min ago → stuck
        sep.setTotalFiles(10);
        sep.setTimeSpent(500);
        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of());

        service.processInferenceCycle();

        ArgumentCaptor<String> msgCaptor = ArgumentCaptor.forClass(String.class);
        verify(statusService).markError(eq("P1"), msgCaptor.capture(), eq(10L), eq(500L));
        org.junit.jupiter.api.Assertions.assertTrue(msgCaptor.getValue().contains("[NFSE-INFERENCE]"));
        verify(resultRepository, never()).findByPrefixAndFinalTypeIsNull(any(), any());
    }

    // AC-05-03: candidates paginated 500/cycle
    @Test
    void shouldUsePageSize500WhenFetchingCandidates() {
        SeparationStatus sep = buildStatus("P1", 0);
        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of());
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of()));

        service.processInferenceCycle();

        ArgumentCaptor<org.springframework.data.domain.Pageable> pageableCaptor =
                ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(resultRepository).findByPrefixAndFinalTypeIsNull(eq("P1"), pageableCaptor.capture());
        assertEquals(0, pageableCaptor.getValue().getPageNumber());
        assertEquals(500, pageableCaptor.getValue().getPageSize());
    }

    @Test
    void shouldMarkDoneWhenNoCandidatesRemain() {
        SeparationStatus sep = buildStatus("P1", 0);
        sep.setTotalFiles(5);
        sep.setTimeSpent(200);
        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of());
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(resultRepository.countByPrefixAndFinalType(eq("P1"), eq("nfse"))).thenReturn(0L);

        service.processInferenceCycle();

        verify(statusService).markDone(eq("P1"), eq(5L), anyLong());
        verify(totalizerService, never()).adjustForInference(any(), anyLong());
    }

    @Test
    void shouldAdjustTotalizerWhenNfseFilesInferred() {
        SeparationStatus sep = buildStatus("P1", 0);
        sep.setTotalFiles(5);
        sep.setTimeSpent(200);
        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of());
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(resultRepository.countByPrefixAndFinalType(eq("P1"), eq("nfse"))).thenReturn(3L);

        service.processInferenceCycle();

        verify(totalizerService).adjustForInference(eq("P1"), eq(3L));
        verify(statusService).markDone(eq("P1"), eq(5L), anyLong());
    }

    // AC-05-05: confidence >= threshold → nfse, file moved
    @Test
    void shouldClassifyAsNfseAndMoveFileWhenConfidentEnough() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");

        NfseInferenceResult candidate = buildCandidate("P1", "P1/files/unknown/nota.xml");
        SeparationStatus sep = buildStatus("P1", 0);

        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of(layout));
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of(candidate)));
        byte[] xml = "<nfse/>".getBytes();
        when(s3Service.readObjectBytes("P1/files/unknown/nota.xml")).thenReturn(xml);
        when(scorerEngine.score(eq(xml), anyList()))
                .thenReturn(List.of(new LayoutScoreResult(layout, 0.95)));

        service.processInferenceCycle();

        ArgumentCaptor<NfseInferenceResult> saved = ArgumentCaptor.forClass(NfseInferenceResult.class);
        verify(resultRepository).save(saved.capture());
        assertEquals("nfse", saved.getValue().getFinalType());
        assertEquals(0.95, saved.getValue().getConfidenceScore(), 0.001);
        assertEquals(layout, saved.getValue().getMatchedLayout());
        assertNotNull(saved.getValue().getProcessedAt());

        verify(s3Service).upload(eq("P1/files/xml/nfse/nota.xml"), eq(xml));
        verify(s3Service).delete("P1/files/unknown/nota.xml");
        verify(statusService).touchAnalysis("P1");
    }

    // AC-05-06: confidence < threshold → unknown, matched_layout_id = null
    @Test
    void shouldClassifyAsUnknownWhenConfidenceBelowThreshold() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);

        NfseInferenceResult candidate = buildCandidate("P1", "P1/files/unknown/nota.xml");
        SeparationStatus sep = buildStatus("P1", 0);

        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of(layout));
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of(candidate)));
        byte[] xml = "<generic/>".getBytes();
        when(s3Service.readObjectBytes("P1/files/unknown/nota.xml")).thenReturn(xml);
        when(scorerEngine.score(eq(xml), anyList()))
                .thenReturn(List.of(new LayoutScoreResult(layout, 0.30)));

        service.processInferenceCycle();

        ArgumentCaptor<NfseInferenceResult> saved = ArgumentCaptor.forClass(NfseInferenceResult.class);
        verify(resultRepository).save(saved.capture());
        assertEquals("unknown", saved.getValue().getFinalType());
        assertNull(saved.getValue().getMatchedLayout());

        verify(s3Service, never()).upload(any(), any());
        verify(s3Service, never()).delete(any());
        verify(statusService).touchAnalysis("P1");
    }

    // AC-05-07: exception in 1 file → score 0.0, scheduler continues
    @Test
    void shouldContinueProcessingWhenOneFileThrowsException() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);

        NfseInferenceResult bad = buildCandidate("P1", "P1/files/unknown/bad.xml");
        NfseInferenceResult good = buildCandidate("P1", "P1/files/unknown/good.xml");
        SeparationStatus sep = buildStatus("P1", 0);

        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of(layout));
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of(bad, good)));
        when(s3Service.readObjectBytes("P1/files/unknown/bad.xml"))
                .thenThrow(new RuntimeException("S3 read failed"));
        when(s3Service.readObjectBytes("P1/files/unknown/good.xml"))
                .thenReturn("<nfse/>".getBytes());
        when(scorerEngine.score(any(), anyList()))
                .thenReturn(List.of(new LayoutScoreResult(layout, 0.95)));

        service.processInferenceCycle();

        ArgumentCaptor<NfseInferenceResult> captor = ArgumentCaptor.forClass(NfseInferenceResult.class);
        verify(resultRepository, org.mockito.Mockito.times(2)).save(captor.capture());

        NfseInferenceResult savedBad = captor.getAllValues().stream()
                .filter(r -> "P1/files/unknown/bad.xml".equals(r.getFileKey()))
                .findFirst().orElseThrow();
        assertEquals("unknown", savedBad.getFinalType());
        assertEquals(0.0, savedBad.getConfidenceScore(), 0.001);

        NfseInferenceResult savedGood = captor.getAllValues().stream()
                .filter(r -> "P1/files/unknown/good.xml".equals(r.getFileKey()))
                .findFirst().orElseThrow();
        assertEquals("nfse", savedGood.getFinalType());
        verify(statusService).touchAnalysis("P1");
    }

    @Test
    void shouldSkipS3DownloadAndMarkUnknownForNonXmlFile() {
        NfseInferenceResult candidate = buildCandidate("P1", "P1/files/unknown/nota.pdf");
        SeparationStatus sep = buildStatus("P1", 0);

        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of());
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of(candidate)));

        service.processInferenceCycle();

        verify(s3Service, never()).readObjectBytes(any());
        ArgumentCaptor<NfseInferenceResult> saved = ArgumentCaptor.forClass(NfseInferenceResult.class);
        verify(resultRepository).save(saved.capture());
        assertEquals("unknown", saved.getValue().getFinalType());
        assertEquals(0.0, saved.getValue().getConfidenceScore(), 0.001);
        assertNull(saved.getValue().getMatchedLayout());
        assertNotNull(saved.getValue().getProcessedAt());
        verify(statusService).touchAnalysis("P1");
    }

    @Test
    void shouldSkipS3DownloadForFileWithNoExtension() {
        NfseInferenceResult candidate = buildCandidate("P1", "P1/files/unknown/arquivo_sem_ext");
        SeparationStatus sep = buildStatus("P1", 0);

        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of());
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of(candidate)));

        service.processInferenceCycle();

        verify(s3Service, never()).readObjectBytes(any());
        ArgumentCaptor<NfseInferenceResult> saved = ArgumentCaptor.forClass(NfseInferenceResult.class);
        verify(resultRepository).save(saved.capture());
        assertEquals("unknown", saved.getValue().getFinalType());
    }

    @Test
    void shouldProcessXmlFileWithUppercaseExtension() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");

        NfseInferenceResult candidate = buildCandidate("P1", "P1/files/unknown/NOTA.XML");
        SeparationStatus sep = buildStatus("P1", 0);

        when(statusService.findPrefixesInAnalysis()).thenReturn(List.of(sep));
        when(configRepository.findFirstByEnabledTrue()).thenReturn(Optional.of(configWith(0.70)));
        when(catalogService.findEnabledLayouts()).thenReturn(List.of(layout));
        when(resultRepository.findByPrefixAndFinalTypeIsNull(eq("P1"), any()))
                .thenReturn(new PageImpl<>(List.of(candidate)));
        byte[] xml = "<nfse/>".getBytes();
        when(s3Service.readObjectBytes("P1/files/unknown/NOTA.XML")).thenReturn(xml);
        when(scorerEngine.score(eq(xml), anyList()))
                .thenReturn(List.of(new LayoutScoreResult(layout, 0.95)));

        service.processInferenceCycle();

        verify(s3Service).readObjectBytes("P1/files/unknown/NOTA.XML");
    }

    // --- helpers ---

    private SeparationStatus buildStatus(String prefix, int minutesAgo) {
        SeparationStatus s = new SeparationStatus();
        s.setPrefix(prefix);
        Instant t = Instant.now().minusSeconds(minutesAgo * 60L);
        s.setUpdatedAt(t);
        s.setCreatedAt(t);
        s.setInferenceStartedAt(t);
        return s;
    }

    private NfseInferenceResult buildCandidate(String prefix, String fileKey) {
        NfseInferenceResult r = new NfseInferenceResult();
        r.setPrefix(prefix);
        r.setFileKey(fileKey);
        r.setOriginalType("UNKNOWN");
        r.setCreatedAt(Instant.now());
        return r;
    }

    private NfseInferenceConfig configWith(double threshold) {
        NfseInferenceConfig c = new NfseInferenceConfig();
        c.setConfidenceThreshold(threshold);
        c.setEnabled(true);
        return c;
    }
}
