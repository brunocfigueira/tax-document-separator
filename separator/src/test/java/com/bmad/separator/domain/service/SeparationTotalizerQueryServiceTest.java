package com.bmad.separator.domain.service;

import com.bmad.separator.domain.model.SeparationTotalizer;
import com.bmad.separator.domain.repository.SeparationTotalizerRepository;
import com.bmad.separator.controller.dto.SeparationTotalizerResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SeparationTotalizerQueryServiceTest {

    @Test
    void shouldReturnPagedResponses() {
        SeparationTotalizerRepository repository = mock(SeparationTotalizerRepository.class);
        SeparationTotalizerQueryService service = new SeparationTotalizerQueryService(repository);

        SeparationTotalizer t = new SeparationTotalizer();
        t.setPrefix("P1");
        t.setXmlType("nfe");
        t.setTotal(5L);
        t.setCreatedAt(Instant.parse("2026-03-30T12:00:00Z"));
        t.setUpdatedAt(Instant.parse("2026-03-30T12:01:00Z"));

        PageRequest expected = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(repository.findByPrefix(eq("P1"), eq(expected))).thenReturn(new PageImpl<>(List.of(t), expected, 1));

        Page<?> result = service.listByPrefix("P1", 0, 20);

        assertEquals(1, result.getTotalElements());
        assertEquals("P1", ((SeparationTotalizerResponse) result.getContent().get(0)).prefix());
        verify(repository).findByPrefix(eq("P1"), eq(expected));
    }
}
