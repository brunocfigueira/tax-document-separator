package com.bmad.separator.domain.service;

import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Detector de tipo de conteúdo de arquivo (XML, TEXT, UNKNOWN).
 *
 * Usa parsing XML para detectar bem-formação; análise de caracteres de controle para TEXT.
 * Rejeita binários conhecidos (PDF, PNG, JPEG, ZIP, GIF) por assinatura de magic bytes.
 */
@Service
public class FileContentDetectionService {

    private static final int SAMPLE_LIMIT = 4096;
    private static final double CONTROL_THRESHOLD = 0.05;

    /**
     * Tipo de conteúdo identificado.
     */
    public enum ContentType {
        XML,
        TEXT,
        UNKNOWN
    }

    /**
     * Detecta se arquivo é XML válido, TEXT simples, ou UNKNOWN (binário/corrupto).
     *
     * @param bytes conteúdo do arquivo
     * @return ContentType
     */
    public ContentType detectType(byte[] bytes) {
        if (isXml(bytes)) {
            return ContentType.XML;
        }
        if (isTextPlain(bytes)) {
            return ContentType.TEXT;
        }
        return ContentType.UNKNOWN;
    }

    boolean isXml(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override public void warning(SAXParseException e) {}
                @Override public void error(SAXParseException e) {}
                @Override public void fatalError(SAXParseException e) throws SAXParseException { throw e; }
            });
            Document document = builder.parse(new InputSource(new ByteArrayInputStream(stripBom(bytes))));
            return document.getDocumentElement() != null;
        } catch (ParserConfigurationException | SAXException | IOException e) {
            return false;
        }
    }

    byte[] stripBom(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            return Arrays.copyOfRange(bytes, 3, bytes.length);
        }
        if (bytes.length >= 2
                && (bytes[0] & 0xFF) == 0xFE
                && (bytes[1] & 0xFF) == 0xFF) {
            return Arrays.copyOfRange(bytes, 2, bytes.length);
        }
        if (bytes.length >= 2
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xFE) {
            return Arrays.copyOfRange(bytes, 2, bytes.length);
        }
        return bytes;
    }

    boolean isTextPlain(byte[] bytes) {
        if (bytes.length == 0 || hasKnownBinarySignature(bytes)) {
            return false;
        }

        int sampleSize = Math.min(bytes.length, SAMPLE_LIMIT);
        int controlChars = 0;

        for (int i = 0; i < sampleSize; i++) {
            int value = bytes[i] & 0xFF;
            if (value == 0) {
                return false;
            }
            if (value < 0x09 || (value > 0x0D && value < 0x20)) {
                controlChars++;
            }
        }

        return (controlChars / (double) sampleSize) < CONTROL_THRESHOLD;
    }

    private boolean hasKnownBinarySignature(byte[] bytes) {
        return startsWith(bytes, 0x25, 0x50, 0x44, 0x46, 0x2D) // %PDF-
                || startsWith(bytes, 0x89, 0x50, 0x4E, 0x47)   // PNG
                || startsWith(bytes, 0xFF, 0xD8, 0xFF)         // JPEG
                || startsWith(bytes, 0x50, 0x4B, 0x03, 0x04)   // ZIP
                || startsWith(bytes, 0x47, 0x49, 0x46, 0x38);  // GIF8
    }

    private boolean startsWith(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((bytes[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}

