package com.bmad.separator.domain.service;

import com.bmad.separator.domain.enums.DocumentType;
import com.bmad.separator.domain.model.SeparationTotalizer;
import com.bmad.separator.domain.repository.SeparationTotalizerRepository;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TotalizerServiceTest {

    @Test
    void shouldCreateAndUpdateTotalsAndDeleteByPrefix() {
        SeparationTotalizerRepository repository = mock(SeparationTotalizerRepository.class);
        TotalizerService service = new TotalizerService(repository);

        when(repository.findByPrefixAndXmlType("P1", "nfe")).thenReturn(Optional.empty());
        SeparationTotalizer existing = new SeparationTotalizer();
        existing.setPrefix("P1");
        existing.setXmlType("nfce");
        when(repository.findByPrefixAndXmlType("P1", "nfce")).thenReturn(Optional.of(existing));

        service.upsertTotals("P1", Map.of(DocumentType.NFE, 2L, DocumentType.NFCE, 3L));

        var captor = forClass(SeparationTotalizer.class);
        verify(repository, times(2)).saveAndFlush(captor.capture());
        Set<String> savedTypes = captor.getAllValues().stream().map(SeparationTotalizer::getXmlType).collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of("nfe", "nfce"), savedTypes);
        SeparationTotalizer created = captor.getAllValues().stream()
                .filter(value -> "nfe".equals(value.getXmlType()))
                .findFirst()
                .orElseThrow();
        assertEquals("P1", created.getPrefix());
        assertEquals(2L, created.getTotal());
        assertNotNull(created.getCreatedAt());
        assertNull(created.getUpdatedAt());

        assertEquals(3L, existing.getTotal());
        assertNotNull(existing.getUpdatedAt());

        service.deleteByPrefix("P1");
        verify(repository).deleteByPrefix("P1");
    }
}
