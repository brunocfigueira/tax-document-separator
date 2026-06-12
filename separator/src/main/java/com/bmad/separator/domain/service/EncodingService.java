package com.bmad.separator.domain.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.nio.ByteBuffer;

/**
 * Detector de encoding e conversor para UTF-8.
 *
 * Detecta: UTF-8 (com/sem BOM), UTF-16 BE/LE, fallback ISO-8859-1.
 * Retorna sempre UTF-8 + identificação do encoding original.
 */
@Service
public class EncodingService {

    private static final Logger log = LoggerFactory.getLogger(EncodingService.class);
    private static final Charset ISO_8859_1 = Charset.forName("ISO-8859-1");

    /**
     * Resultado de detecção: bytes em UTF-8 + nome do encoding original.
     */
    public record EncodingResult(byte[] utf8Bytes, String encoding) {
    }

    /**
     * Detecta encoding de array de bytes e retorna convertido para UTF-8.
     *
     * @param raw bytes brutos
     * @return EncodingResult (sempre UTF-8 bytes)
     * @throws IOException se leitura falhar
     */
    public EncodingResult detectAndConvert(byte[] raw) throws IOException {
        return detectAndConvertInternal(raw);
    }

    /**
     * Lê InputStream inteiro e detecta/converte encoding.
     *
     * @param inputStream stream para ler
     * @return EncodingResult (sempre UTF-8 bytes)
     * @throws IOException se leitura/conversão falhar
     */
    public EncodingResult detectAndConvert(InputStream inputStream) throws IOException {
        return detectAndConvertInternal(readAll(inputStream));
    }

    private EncodingResult detectAndConvertInternal(byte[] raw) throws IOException {
        if (raw.length == 0) {
            return new EncodingResult(raw, "UTF-8");
        }

        if (hasPrefix(raw, new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF})) {
            return new EncodingResult(Arrays.copyOfRange(raw, 3, raw.length), "UTF-8-BOM");
        }

        if (hasPrefix(raw, new byte[]{(byte) 0xFF, (byte) 0xFE})) {
            String decoded = new String(raw, 2, raw.length - 2, StandardCharsets.UTF_16LE);
            return new EncodingResult(decoded.getBytes(StandardCharsets.UTF_8), "UTF-16LE");
        }

        if (hasPrefix(raw, new byte[]{(byte) 0xFE, (byte) 0xFF})) {
            String decoded = new String(raw, 2, raw.length - 2, StandardCharsets.UTF_16BE);
            return new EncodingResult(decoded.getBytes(StandardCharsets.UTF_8), "UTF-16BE");
        }

        if (isValidUtf8(raw)) {
            return new EncodingResult(raw, "UTF-8");
        }

        log.warn("Encoding não identificado como UTF-8/UTF-16. Aplicando fallback ISO-8859-1.");
        String decoded = new String(raw, ISO_8859_1);
        return new EncodingResult(decoded.getBytes(StandardCharsets.UTF_8), "ISO-8859-1");
    }

    private static boolean hasPrefix(byte[] source, byte[] prefix) {
        if (source.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (source[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static byte[] readAll(InputStream inputStream) throws IOException {
        try (InputStream in = inputStream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static boolean isValidUtf8(byte[] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
}

