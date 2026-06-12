package com.bmad.separator.domain.service;

import com.bmad.separator.domain.enums.DocumentType;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Classificador de tipo de documento fiscal por análise de namespace e marcadores XML.
 *
 * Examina primeiros 4KB de XML UTF-8 para identificar NFe, NFCE, CTE, CTEOS, MDFE, CFE, ESOCIAL.
 * Precedência: namespace → modelo (mod tag) → tag específica → UNKNOWN.
 */
@Service
public class XmlClassifierService {
    private static final int XML_HEAD_LIMIT = 4096;
    private static final String NS_NFE = "http://www.portalfiscal.inf.br/nfe";
    private static final String NS_CTE = "http://www.portalfiscal.inf.br/cte";
    private static final String NS_CTEOS = "http://www.portalfiscal.inf.br/cteos";
    private static final String NS_MDFE = "http://www.portalfiscal.inf.br/mdfe";
    private static final String MODEL_55 = "<mod>55</mod>";
    private static final String MODEL_65 = "<mod>65</mod>";
    private static final String MODEL_67 = "<mod>67</mod>";
    private static final String ESOCIAL_MARKER = "esocial";
    private static final String XML_MARKER = "<";
    private static final String CFE_MARKER = "<cfe";

    /**
     * Classifica documento XML baseado em namespace e marcadores.
     *
     * @param utf8XmlBytes conteúdo XML em UTF-8
     * @return tipo identificado (NFE, NFCE, CTE, CTEOS, CFE, ESOCIAL, ou UNKNOWN)
     */
    public DocumentType classify(byte[] utf8XmlBytes) {
        String head = new String(
                utf8XmlBytes,
                0,
                Math.min(utf8XmlBytes.length, XML_HEAD_LIMIT),
                StandardCharsets.UTF_8
        ).toLowerCase();

        if (head.contains(NS_NFE)) {
            if (head.contains(MODEL_55)) {
                return DocumentType.NFE;
            }
            if (head.contains(MODEL_65)) {
                return DocumentType.NFCE;
            }
            return DocumentType.UNKNOWN;
        }

        if (head.contains(NS_CTEOS)) {
            return DocumentType.CTEOS;
        }

        if (head.contains(NS_CTE)) {
            if (head.contains(MODEL_67)) {
                return DocumentType.CTEOS;
            }
            return DocumentType.CTE;
        }

        if (head.contains(NS_MDFE)) {
            return DocumentType.MDFE;
        }

        if (head.contains(CFE_MARKER)) {
            return DocumentType.CFE;
        }

        if (head.contains(ESOCIAL_MARKER)) {
            return DocumentType.ESOCIAL;
        }

        if (head.contains(XML_MARKER)) {
            return DocumentType.UNKNOWN;
        }

        return DocumentType.UNKNOWN;
    }
}

