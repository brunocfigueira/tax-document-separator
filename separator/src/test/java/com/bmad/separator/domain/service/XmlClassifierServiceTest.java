package com.bmad.separator.domain.service;

import com.bmad.separator.domain.enums.DocumentType;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class XmlClassifierServiceTest {

    private final XmlClassifierService service = new XmlClassifierService();

    @Test
    void shouldClassifyNfe() {
        String xml = "<NFe xmlns=\"http://www.portalfiscal.inf.br/nfe\"><mod>55</mod></NFe>";
        assertEquals(DocumentType.NFE, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyUnknownWhenNoXmlSignature() {
        String data = "plain text";
        assertEquals(DocumentType.UNKNOWN, service.classify(data.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyNfce() {
        String xml = "<NFe xmlns=\"http://www.portalfiscal.inf.br/nfe\"><mod>65</mod></NFe>";
        assertEquals(DocumentType.NFCE, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // AC-04-01: NFe namespace sem mod=55/65 → UNKNOWN (Phase 2 infere)
    @Test
    void shouldClassifyUnknownWhenNfeNamespaceWithoutKnownModel() {
        String xml = "<NFe xmlns=\"http://www.portalfiscal.inf.br/nfe\"><mod>99</mod></NFe>";
        assertEquals(DocumentType.UNKNOWN, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyCte() {
        String xml = "<CTe xmlns=\"http://www.portalfiscal.inf.br/cte\"></CTe>";
        assertEquals(DocumentType.CTE, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyCteos() {
        String xml = "<CTeOS xmlns=\"http://www.portalfiscal.inf.br/cteos\"></CTeOS>";
        assertEquals(DocumentType.CTEOS, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // CTe-OS usando namespace /cte (padrão real) com mod=67
    @Test
    void shouldClassifyCteosWhenCteNamespaceWithMod67() {
        String xml = "<cteOSProc xmlns=\"http://www.portalfiscal.inf.br/cte\">"
                + "<CTeOS><infCte><ide><mod>67</mod></ide></infCte></CTeOS>"
                + "</cteOSProc>";
        assertEquals(DocumentType.CTEOS, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // CTe normal (mod != 67) não deve ser afetado pela nova regra
    @Test
    void shouldClassifyCteSteelWhenCteNamespaceWithoutMod67() {
        String xml = "<CTe xmlns=\"http://www.portalfiscal.inf.br/cte\"><mod>57</mod></CTe>";
        assertEquals(DocumentType.CTE, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyCfe() {
        String xml = "<CFe></CFe>";
        assertEquals(DocumentType.CFE, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // AC-04-01: XML genérico sem marcador determinístico → UNKNOWN
    @Test
    void shouldClassifyUnknownWhenGenericXml() {
        String xml = "<QualquerTag></QualquerTag>";
        assertEquals(DocumentType.UNKNOWN, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyMdfe() {
        String xml = "<mdfeProc versao=\"3.00\" xmlns=\"http://www.portalfiscal.inf.br/mdfe\"></mdfeProc>";
        assertEquals(DocumentType.MDFE, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void shouldClassifyEsocialWhenMarkerExists() {
        String xml = "<eSocial xmlns=\"http://www.esocial.gov.br/schema\">...</eSocial>";
        assertEquals(DocumentType.ESOCIAL, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // AC-04-02: XML ABRASF válido → UNKNOWN (inferência é Phase 2)
    @Test
    void shouldClassifyUnknownForAbrasfXml() {
        String xml = "<CompNfse xmlns=\"http://www.abrasf.org.br/nfse.xsd\">"
                + "<InfNfse><PrestadorServico/></InfNfse>"
                + "</CompNfse>";
        assertEquals(DocumentType.UNKNOWN, service.classify(xml.getBytes(StandardCharsets.UTF_8)));
    }
}
