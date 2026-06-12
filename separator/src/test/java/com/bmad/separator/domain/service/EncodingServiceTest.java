package com.bmad.separator.domain.service;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class EncodingServiceTest {

    private final EncodingService service = new EncodingService();

    @Test
    void shouldRemoveUtf8Bom() throws Exception {
        byte[] content = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '<', 'a', '/' , '>'};
        EncodingService.EncodingResult result = service.detectAndConvert(new ByteArrayInputStream(content));
        assertEquals("UTF-8-BOM", result.encoding());
        assertFalse(result.utf8Bytes()[0] == (byte) 0xEF);
    }

    @Test
    void shouldKeepUtf8() throws Exception {
        byte[] content = "<xml/>".getBytes(StandardCharsets.UTF_8);
        EncodingService.EncodingResult result = service.detectAndConvert(new ByteArrayInputStream(content));
        assertEquals("UTF-8", result.encoding());
        assertEquals("<xml/>", new String(result.utf8Bytes(), StandardCharsets.UTF_8));
    }

    @Test
    void shouldHandleEmptyContent() throws Exception {
        byte[] content = new byte[0];
        EncodingService.EncodingResult result = service.detectAndConvert(content);
        assertEquals("UTF-8", result.encoding());
        assertArrayEquals(content, result.utf8Bytes());
    }

    @Test
    void shouldConvertUtf16LeBomToUtf8() throws Exception {
        byte[] payload = "<a/>".getBytes(StandardCharsets.UTF_16LE);
        byte[] content = new byte[payload.length + 2];
        content[0] = (byte) 0xFF;
        content[1] = (byte) 0xFE;
        System.arraycopy(payload, 0, content, 2, payload.length);

        EncodingService.EncodingResult result = service.detectAndConvert(content);

        assertEquals("UTF-16LE", result.encoding());
        assertEquals("<a/>", new String(result.utf8Bytes(), StandardCharsets.UTF_8));
    }

    @Test
    void shouldConvertUtf16BeBomToUtf8() throws Exception {
        byte[] payload = "<a/>".getBytes(StandardCharsets.UTF_16BE);
        byte[] content = new byte[payload.length + 2];
        content[0] = (byte) 0xFE;
        content[1] = (byte) 0xFF;
        System.arraycopy(payload, 0, content, 2, payload.length);

        EncodingService.EncodingResult result = service.detectAndConvert(content);

        assertEquals("UTF-16BE", result.encoding());
        assertEquals("<a/>", new String(result.utf8Bytes(), StandardCharsets.UTF_8));
    }

    @Test
    void shouldFallbackToIso88591() throws Exception {
        byte[] content = new byte[]{(byte) 0xE9};
        EncodingService.EncodingResult result = service.detectAndConvert(content);
        assertEquals("ISO-8859-1", result.encoding());
        assertEquals("é", new String(result.utf8Bytes(), StandardCharsets.UTF_8));
    }
}

