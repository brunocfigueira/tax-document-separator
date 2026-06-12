package com.bmad.separator.domain.service;

import com.bmad.separator.controller.dto.SeparationMessage;
import com.bmad.separator.domain.enums.DocumentType;
import com.bmad.separator.domain.processing.ObjectProcessingResult;
import com.bmad.separator.domain.processing.SystemHealthService;
import com.bmad.separator.domain.processing.VolumeCalibrationService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.ExecutorCompletionService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

class SeparationServiceTest {

    private SeparationService newService(
            S3Service s3Service,
            XmlClassifierService classifier,
            FileContentDetectionService detector,
            EncodingService encoding,
            StatusService statusService,
            TotalizerService totalizerService,
            ExecutorService executor
    ) {
        return new SeparationService(
                s3Service,
                classifier,
                detector,
                encoding,
                statusService,
                totalizerService,
                executor,
                new VolumeCalibrationService(),
                new SystemHealthService(),
                64,
                1000,
                2,
                8,
                2000,
                5000L,
                250L,
                1000,
                true,
                10_000L,
                50_000L,
                4,
                8,
                8,
                3_000,
                2_000,
                1_000
        );
    }

    private SeparationService newServiceCustom(
            S3Service s3Service,
            XmlClassifierService classifier,
            FileContentDetectionService detector,
            EncodingService encoding,
            StatusService statusService,
            TotalizerService totalizerService,
            ExecutorService executor,
            int metricsLogEvery,
            long lowThreshold,
            long mediumThreshold
    ) {
        return new SeparationService(
                s3Service,
                classifier,
                detector,
                encoding,
                statusService,
                totalizerService,
                executor,
                new VolumeCalibrationService(),
                new SystemHealthService(),
                64,
                1000,
                2,
                8,
                2000,
                5000L,
                250L,
                metricsLogEvery,
                true,
                lowThreshold,
                mediumThreshold,
                4,
                8,
                8,
                3_000,
                2_000,
                1_000
        );
    }

    @Test
    void shouldProcessAndMarkDone() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            S3Object object = S3Object.builder().key("AEDR02/files/nota.xml").build();

            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(object), null));
            when(s3Service.readObjectBytes("AEDR02/files/nota.xml"))
                    .thenReturn("<xml/>".getBytes());
            when(detector.detectType(any(byte[].class))).thenReturn(FileContentDetectionService.ContentType.XML);
            when(encoding.detectAndConvert(any(byte[].class))).thenReturn(
                    new EncodingService.EncodingResult("<xml/>".getBytes(), "UTF-8")
            );
            when(classifier.classify(any())).thenReturn(DocumentType.NFSE);

            service.process(new SeparationMessage("AEDR02"));

            verify(s3Service, times(1)).upload(eq("AEDR02/files/xml/nfse/nota.xml"), any());
            verify(totalizerService, times(1)).upsertTotals(
                    eq("AEDR02"),
                    argThat(map -> map.get(DocumentType.NFSE) == 1L)
            );
            verify(statusService, times(1)).createRunning("AEDR02");
            verify(statusService, times(1)).markDone(eq("AEDR02"), eq(1L), any(Long.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldMarkErrorWhenPrefixFolderIsEmpty() {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);

            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(), null));

            service.process(new SeparationMessage("AEDR02"));

            verify(statusService, times(1)).markNoFilesFound(eq("AEDR02"), any(Long.class));
            verify(totalizerService, never()).upsertTotals(any(), any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldMarkErrorWhenProcessingHasFileFailures() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            S3Object object = S3Object.builder().key("AEDR02/files/nota.xml").build();
            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(object), null));
            when(s3Service.readObjectBytes("AEDR02/files/nota.xml")).thenThrow(new RuntimeException("falha"));

            service.process(new SeparationMessage("AEDR02"));

            verify(statusService, times(1)).markError(eq("AEDR02"), any(), eq(1L), any(Long.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldMarkErrorWhenPersistTotalsFails() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            S3Object object = S3Object.builder().key("AEDR02/files/nota.xml").build();
            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(object), null));
            when(s3Service.readObjectBytes("AEDR02/files/nota.xml"))
                    .thenReturn("<xml/>".getBytes());
            when(detector.detectType(any(byte[].class))).thenReturn(FileContentDetectionService.ContentType.XML);
            when(encoding.detectAndConvert(any(byte[].class))).thenReturn(
                    new EncodingService.EncodingResult("<xml/>".getBytes(), "UTF-8")
            );
            when(classifier.classify(any())).thenReturn(DocumentType.NFSE);
            doThrow(new RuntimeException("db-fail")).when(totalizerService).upsertTotals(any(), any());

            RuntimeException ex = org.junit.jupiter.api.Assertions.assertThrows(
                    RuntimeException.class,
                    () -> service.process(new SeparationMessage("AEDR02"))
            );

            org.junit.jupiter.api.Assertions.assertEquals("db-fail", ex.getMessage());
            verify(statusService, times(1)).markError(eq("AEDR02"), org.mockito.ArgumentMatchers.contains("Falha ao persistir"), eq(1L), any(Long.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRouteTxtAsEfdWithoutEncodingAndClassification() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            S3Object object = S3Object.builder().key("AEDR02/files/livro.txt").build();
            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(object), null));
            when(s3Service.readObjectBytes("AEDR02/files/livro.txt")).thenReturn("conteudo".getBytes());
            when(detector.detectType(any(byte[].class))).thenReturn(FileContentDetectionService.ContentType.TEXT);

            service.process(new SeparationMessage("AEDR02"));

            verify(s3Service, times(1)).upload(eq("AEDR02/files/txt/efd/livro.txt"), any());
            verify(encoding, never()).detectAndConvert(any(byte[].class));
            verify(classifier, never()).classify(any());
            verify(totalizerService, times(1)).upsertTotals(
                    eq("AEDR02"),
                    argThat(map -> map.get(DocumentType.EFD) == 1L)
            );
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldRouteUnsupportedExtensionsAsUnknown() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            S3Object folder = S3Object.builder().key("AEDR02/files/").build();
            S3Object csv = S3Object.builder().key("AEDR02/files/arquivo.csv").build();
            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(folder, csv), null));
            when(s3Service.readObjectBytes("AEDR02/files/arquivo.csv")).thenReturn("bytes".getBytes());
            when(detector.detectType(any(byte[].class))).thenReturn(FileContentDetectionService.ContentType.UNKNOWN);

            service.process(new SeparationMessage("AEDR02"));

            verify(s3Service, times(1)).upload(eq("AEDR02/files/unknown/arquivo.csv"), any());
            verify(encoding, never()).detectAndConvert(any(byte[].class));
            verify(classifier, never()).classify(any());
            verify(totalizerService, times(1)).upsertTotals(
                    eq("AEDR02"),
                    argThat(map -> map.get(DocumentType.UNKNOWN) == 1L)
            );
            verify(statusService, times(1)).setAnalysis(
                    eq("AEDR02"),
                    argThat(keys -> keys.size() == 1 && keys.get(0).contains("unknown/arquivo.csv")),
                    eq(1L),
                    any(Long.class)
            );
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldIgnoreOutputFoldersAndProcessOnlySourceRootFiles() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            S3Object sourceXml = S3Object.builder().key("AEDR02/files/origem.xml").build();
            S3Object outputXml = S3Object.builder().key("AEDR02/files/xml/nfse/ja-processado.xml").build();
            S3Object outputTxt = S3Object.builder().key("AEDR02/files/txt/efd/ja-processado.txt").build();
            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(sourceXml, outputXml, outputTxt), null));
            when(s3Service.readObjectBytes("AEDR02/files/origem.xml"))
                    .thenReturn("<xml/>".getBytes());
            when(detector.detectType(any(byte[].class))).thenReturn(FileContentDetectionService.ContentType.XML);
            when(encoding.detectAndConvert(any(byte[].class))).thenReturn(
                    new EncodingService.EncodingResult("<xml/>".getBytes(), "UTF-8")
            );
            when(classifier.classify(any())).thenReturn(DocumentType.NFSE);

            service.process(new SeparationMessage("AEDR02"));

            verify(s3Service, times(1)).readObjectBytes("AEDR02/files/origem.xml");
            verify(s3Service, never()).readObjectBytes("AEDR02/files/xml/nfse/ja-processado.xml");
            verify(s3Service, never()).readObjectBytes("AEDR02/files/txt/efd/ja-processado.txt");
            verify(statusService, times(1)).markDone(eq("AEDR02"), eq(1L), any(Long.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldWrapFutureFailureAsIllegalState() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            var method = SeparationService.class.getDeclaredMethod("getFutureResult", java.util.concurrent.Future.class);
            method.setAccessible(true);
            FutureTask<Object> task = new FutureTask<>(() -> {
                throw new RuntimeException("boom");
            });
            task.run();

            InvocationTargetException ex = org.junit.jupiter.api.Assertions.assertThrows(
                    InvocationTargetException.class,
                    () -> method.invoke(service, task)
            );
            org.junit.jupiter.api.Assertions.assertTrue(ex.getCause() instanceof IllegalStateException);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldHandleTierChangeAndPeriodicMetricsLoggingBranch() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newServiceCustom(
                    s3Service, classifier, detector, encoding, statusService, totalizerService, executor, 1, 1, 2
            );
            S3Object object1 = S3Object.builder().key("AEDR02/files/1.xml").build();
            S3Object object2 = S3Object.builder().key("AEDR02/files/2.xml").build();
            when(statusService.hasRunningProcess("AEDR02")).thenReturn(false);
            when(statusService.getMainStatus("AEDR02")).thenReturn(null);
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq(null), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(object1), "token"));
            when(s3Service.listObjectsPage(eq("AEDR02/files/"), eq("token"), eq(1000)))
                    .thenReturn(new S3Service.S3Page(List.of(object2), null));
            when(s3Service.readObjectBytes(any())).thenReturn("<xml/>".getBytes());
            when(detector.detectType(any(byte[].class))).thenReturn(FileContentDetectionService.ContentType.XML);
            when(encoding.detectAndConvert(any(byte[].class)))
                    .thenReturn(new EncodingService.EncodingResult("<xml/>".getBytes(), "UTF-8"));
            when(classifier.classify(any())).thenReturn(DocumentType.NFSE);

            service.process(new SeparationMessage("AEDR02"));

            verify(statusService, times(1)).markDone(eq("AEDR02"), eq(2L), any(Long.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldAbortSilentlyWhenPrefixIsRunning() {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            when(statusService.getMainStatus("AEDR02")).thenReturn(com.bmad.separator.domain.enums.ProcessingStatus.R);

            service.process(new SeparationMessage("AEDR02"));

            verify(statusService, never()).createRunning(any());
            verify(s3Service, never()).listObjectsPage(any(), any(), any(Integer.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldAbortSilentlyWhenPrefixIsInAnalysis() {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);
            when(statusService.getMainStatus("AEDR02")).thenReturn(com.bmad.separator.domain.enums.ProcessingStatus.A);

            service.process(new SeparationMessage("AEDR02"));

            verify(statusService, never()).createRunning(any());
            verify(s3Service, never()).listObjectsPage(any(), any(), any(Integer.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldHandleInterruptedPathsInPrivateConcurrentMethods() throws Exception {
        S3Service s3Service = Mockito.mock(S3Service.class);
        XmlClassifierService classifier = Mockito.mock(XmlClassifierService.class);
        FileContentDetectionService detector = Mockito.mock(FileContentDetectionService.class);
        EncodingService encoding = Mockito.mock(EncodingService.class);
        StatusService statusService = Mockito.mock(StatusService.class);
        TotalizerService totalizerService = Mockito.mock(TotalizerService.class);
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            SeparationService service = newService(s3Service, classifier, detector, encoding, statusService, totalizerService, executor);

            var takeNext = SeparationService.class.getDeclaredMethod("takeNext", java.util.concurrent.CompletionService.class);
            takeNext.setAccessible(true);
            ExecutorCompletionService<ObjectProcessingResult> completionService = new ExecutorCompletionService<>(executor);
            Thread.currentThread().interrupt();
            InvocationTargetException takeEx = org.junit.jupiter.api.Assertions.assertThrows(
                    InvocationTargetException.class,
                    () -> takeNext.invoke(service, completionService)
            );
            org.junit.jupiter.api.Assertions.assertTrue(takeEx.getCause() instanceof IllegalStateException);
            Thread.interrupted();

            Class<?> fileTaskClass = Class.forName("com.bmad.separator.domain.service.SeparationService$FileTask");
            var constructor = fileTaskClass.getDeclaredConstructor(SeparationService.class, String.class, String.class);
            constructor.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.concurrent.Callable<ObjectProcessingResult> task =
                    (java.util.concurrent.Callable<ObjectProcessingResult>) constructor.newInstance(service, "P1", "P1/files/a.xml");

            Thread.currentThread().interrupt();
            ObjectProcessingResult result = task.call();
            Thread.interrupted();

            org.junit.jupiter.api.Assertions.assertTrue(result.hasError());
            org.junit.jupiter.api.Assertions.assertEquals("thread interrompida", result.error());
        } finally {
            executor.shutdownNow();
        }
    }
}

