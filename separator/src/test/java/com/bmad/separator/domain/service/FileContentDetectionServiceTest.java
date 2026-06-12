package com.bmad.separator.domain.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileContentDetectionServiceTest {

    private final FileContentDetectionService service = new FileContentDetectionService();

    @Test
    void shouldDetectXmlByContent() {
        byte[] xml = "<root><a>1</a></root>".getBytes(StandardCharsets.UTF_8);
        assertEquals(FileContentDetectionService.ContentType.XML, service.detectType(xml));
    }

    @Test
    void shouldDetectTextByContent() {
        byte[] text = "linha 1\nlinha 2\nlinha 3".getBytes(StandardCharsets.UTF_8);
        assertEquals(FileContentDetectionService.ContentType.TEXT, service.detectType(text));
    }

    @Test
    void shouldDetectPdfAsUnknown() {
        byte[] pdf = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>".getBytes(StandardCharsets.US_ASCII);
        assertEquals(FileContentDetectionService.ContentType.UNKNOWN, service.detectType(pdf));
    }

    @Test
    void shouldRejectXmlWithDoctype() {
        byte[] xml = "<!DOCTYPE root [ <!ENTITY xxe SYSTEM \"file:///etc/passwd\"> ]><root>&xxe;</root>"
                .getBytes(StandardCharsets.UTF_8);
        assertFalse(service.isXml(xml));
    }

    @Test
    void shouldDetectControlHeavyBinaryAsNotText() {
        byte[] binary = new byte[]{0x01, 0x02, 0x03, 0x04, 0x00, 0x05};
        assertFalse(service.isTextPlain(binary));
    }

    @Test
    void shouldTreatEmptyAsUnknown() {
        assertEquals(FileContentDetectionService.ContentType.UNKNOWN, service.detectType(new byte[0]));
    }

    @Test
    void shouldAllowUtf8TextWithAccents() {
        byte[] text = "ação, fiscalização, eSocial".getBytes(StandardCharsets.UTF_8);
        assertTrue(service.isTextPlain(text));
    }

    @Test
    void shouldDetectXmlWithUtf8Bom() {
        byte[] xml = "<root><a>1</a></root>".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = withUtf8Bom(xml);
        assertTrue(service.isXml(withBom));
        assertEquals(FileContentDetectionService.ContentType.XML, service.detectType(withBom));
    }

    @Test
    void shouldStripUtf8Bom() {
        byte[] payload = "data".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = withUtf8Bom(payload);
        assertArrayEquals(payload, service.stripBom(withBom));
    }

    @Test
    void shouldStripUtf16BeBom() {
        byte[] payload = new byte[]{0x00, 0x3C};
        byte[] withBom = new byte[]{(byte) 0xFE, (byte) 0xFF, 0x00, 0x3C};
        assertArrayEquals(payload, service.stripBom(withBom));
    }

    @Test
    void shouldStripUtf16LeBom() {
        byte[] payload = new byte[]{0x3C, 0x00};
        byte[] withBom = new byte[]{(byte) 0xFF, (byte) 0xFE, 0x3C, 0x00};
        assertArrayEquals(payload, service.stripBom(withBom));
    }

    @Test
    void shouldReturnSameArrayWhenNoBom() {
        byte[] noBom = "<root/>".getBytes(StandardCharsets.UTF_8);
        assertSame(noBom, service.stripBom(noBom));
    }

    private static byte[] withUtf8Bom(byte[] data) {
        byte[] result = new byte[3 + data.length];
        result[0] = (byte) 0xEF;
        result[1] = (byte) 0xBB;
        result[2] = (byte) 0xBF;
        System.arraycopy(data, 0, result, 3, data.length);
        return result;
    }
}

