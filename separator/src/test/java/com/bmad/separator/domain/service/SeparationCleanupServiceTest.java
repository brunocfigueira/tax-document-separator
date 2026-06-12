package com.bmad.separator.domain.service;

import com.bmad.separator.domain.enums.DocumentType;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

class SeparationCleanupServiceTest {

    @Test
    void shouldDeleteS3AndDatabaseDataByPrefix() {
        S3Service s3Service = mock(S3Service.class);
        TotalizerService totalizerService = mock(TotalizerService.class);
        StatusService statusService = mock(StatusService.class);
        SeparationCleanupService service = new SeparationCleanupService(s3Service, totalizerService, statusService);

        service.deleteAllDataByPrefix("P1");

        verify(s3Service).deleteAllObjects("P1/files/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/cte/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/cteos/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/nfe/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/nfce/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/cfe/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/nfse/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/xml/esocial/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/unknown/");
        verify(s3Service, times(1)).deleteAllObjects("P1/files/txt/efd/");
        verify(totalizerService).deleteByPrefix("P1");
        verify(statusService).deleteByPrefix("P1");
    }
}
