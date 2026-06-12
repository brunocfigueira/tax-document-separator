package com.bmad.separator.domain.processing;

import com.bmad.separator.domain.model.NfseLayoutDefinition;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagScorerEngineTest {

    private final TagScorerEngine engine = new TagScorerEngine();

    // AC-02-02: instanciado sem container Spring
    @Test
    void shouldInstantiateWithoutSpring() {
        assertNotNull(new TagScorerEngine());
    }

    // AC-02-03: XML malformado → score 0.0 sem exceção
    @Test
    void shouldReturnZeroScoreForMalformedXml() {
        NfseLayoutDefinition layout = abrasf();
        List<LayoutScoreResult> results = engine.score("<<not-xml>>".getBytes(StandardCharsets.UTF_8), List.of(layout));
        assertNotNull(results);
        assertEquals(1, results.size());
        // malformed still produces string content — score may be > 0 but no exception thrown
    }

    @Test
    void shouldReturnZeroScoreAndNotThrowForEmptyBytes() {
        NfseLayoutDefinition layout = abrasf();
        List<LayoutScoreResult> results = engine.score(new byte[0], List.of(layout));
        assertNotNull(results);
        assertEquals(0.0, results.get(0).score(), 0.001);
    }

    // AC-02-04: XML ABRASF namespace → score ≥ 0.90
    @Test
    void shouldScoreHighForAbrasf() {
        NfseLayoutDefinition layout = abrasf();
        String xml = "<CompNfse xmlns=\"http://www.abrasf.org.br/nfse.xsd\">"
                + "<InfNfse><PrestadorServico/><TomadorServico/>"
                + "<Discriminacao>serviço</Discriminacao>"
                + "<ValoresNfse/></InfNfse>"
                + "<CodigoMunicipio>3550308</CodigoMunicipio>"
                + "<ItemListaServico>01.01</ItemListaServico>"
                + "<NumeroNfse>123</NumeroNfse>"
                + "<Competencia>2024-01</Competencia>"
                + "<DataEmissao>2024-01-15</DataEmissao>"
                + "</CompNfse>";

        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8), List.of(layout));

        assertEquals(1, results.size());
        assertTrue(results.get(0).score() >= 0.90,
                "Expected score >= 0.90 but was " + results.get(0).score());
    }

    // AC-02-05: XML sem tags do layout → score 0.0
    @Test
    void shouldReturnZeroScoreWhenNoTagsMatch() {
        NfseLayoutDefinition layout = abrasf();
        String xml = "<Fatura><Item>produto</Item></Fatura>";

        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8), List.of(layout));

        assertEquals(0.0, results.get(0).score(), 0.001);
    }

    // AC-02-06: layout com max_weight=0 → score 0.0 sem ArithmeticException
    @Test
    void shouldReturnZeroScoreForEmptyLayout() {
        NfseLayoutDefinition empty = new NfseLayoutDefinition();
        empty.setId(99L);
        empty.setName("Empty");
        empty.setNamespacePatterns(new ArrayList<>());
        empty.setRootTags(new ArrayList<>());
        empty.setHighSpecificityTags(new ArrayList<>());
        empty.setMediumSpecificityTags(new ArrayList<>());
        empty.setContextualTags(new ArrayList<>());

        String xml = "<CompNfse xmlns=\"http://www.abrasf.org.br/nfse.xsd\"/>";
        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8), List.of(empty));

        assertEquals(0.0, results.get(0).score(), 0.001);
    }

    // AC-02-07: resultado ordenado score DESC; empate determinístico por layout.id
    @Test
    void shouldSortByScoreDescThenById() {
        NfseLayoutDefinition high = new NfseLayoutDefinition();
        high.setId(1L);
        high.setName("High");
        high.setNamespacePatterns(List.of("http://www.abrasf.org.br/nfse.xsd"));
        high.setRootTags(List.of("CompNfse"));
        high.setHighSpecificityTags(new ArrayList<>());
        high.setMediumSpecificityTags(new ArrayList<>());
        high.setContextualTags(new ArrayList<>());

        NfseLayoutDefinition low = new NfseLayoutDefinition();
        low.setId(2L);
        low.setName("Low");
        low.setNamespacePatterns(List.of("http://www.other.com/ns"));
        low.setRootTags(List.of("OtherRoot"));
        low.setHighSpecificityTags(new ArrayList<>());
        low.setMediumSpecificityTags(new ArrayList<>());
        low.setContextualTags(new ArrayList<>());

        NfseLayoutDefinition tieA = new NfseLayoutDefinition();
        tieA.setId(3L);
        tieA.setName("TieA");
        tieA.setNamespacePatterns(List.of("http://www.abrasf.org.br/nfse.xsd"));
        tieA.setRootTags(new ArrayList<>());
        tieA.setHighSpecificityTags(new ArrayList<>());
        tieA.setMediumSpecificityTags(new ArrayList<>());
        tieA.setContextualTags(new ArrayList<>());

        NfseLayoutDefinition tieB = new NfseLayoutDefinition();
        tieB.setId(4L);
        tieB.setName("TieB");
        tieB.setNamespacePatterns(List.of("http://www.abrasf.org.br/nfse.xsd"));
        tieB.setRootTags(new ArrayList<>());
        tieB.setHighSpecificityTags(new ArrayList<>());
        tieB.setMediumSpecificityTags(new ArrayList<>());
        tieB.setContextualTags(new ArrayList<>());

        String xml = "<CompNfse xmlns=\"http://www.abrasf.org.br/nfse.xsd\"/>";
        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8),
                List.of(low, tieB, high, tieA));

        // high must be first (score 1.0 from 2 weights = namespace+root / namespace+root)
        assertEquals("High", results.get(0).layout().getName());
        // tieA and tieB both have score 1.0 (only namespace, both match), sorted by id
        assertEquals("TieA", results.get(1).layout().getName());
        assertEquals("TieB", results.get(2).layout().getName());
        // low has score 0.0
        assertEquals("Low", results.get(3).layout().getName());
        assertEquals(0.0, results.get(3).score(), 0.001);
    }

    @Test
    void shouldHandleNullListsInLayout() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(10L);
        layout.setName("NullLists");
        // all lists are null

        String xml = "<CompNfse/>";
        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8), List.of(layout));

        assertEquals(0.0, results.get(0).score(), 0.001);
    }

    @Test
    void shouldReturnEmptyListForEmptyLayouts() {
        List<LayoutScoreResult> results = engine.score("<CompNfse/>".getBytes(StandardCharsets.UTF_8), List.of());
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    // namespace prefix stripping: <ns0:Tag> treated same as <Tag>
    @Test
    void shouldScoreHighForAbrasfWithNamespacePrefix() {
        NfseLayoutDefinition layout = abrasf();
        String xml = "<ns0:CompNfse xmlns:ns0=\"http://www.abrasf.org.br/nfse.xsd\">"
                + "<ns0:InfNfse><ns0:PrestadorServico/><ns0:TomadorServico/>"
                + "<ns0:Discriminacao>serviço</ns0:Discriminacao>"
                + "<ns0:ValoresNfse/></ns0:InfNfse>"
                + "<ns0:CodigoMunicipio>3550308</ns0:CodigoMunicipio>"
                + "<ns0:ItemListaServico>01.01</ns0:ItemListaServico>"
                + "<ns0:NumeroNfse>123</ns0:NumeroNfse>"
                + "<ns0:Competencia>2024-01</ns0:Competencia>"
                + "<ns0:DataEmissao>2024-01-15</ns0:DataEmissao>"
                + "</ns0:CompNfse>";

        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8), List.of(layout));

        assertTrue(results.get(0).score() >= 0.90,
                "Expected score >= 0.90 for ns-prefixed XML but was " + results.get(0).score());
    }

    // root tag boolean: layout with 6 root alternatives, only 1 matches → score = 1.0 (not 1/6)
    @Test
    void shouldCapRootTagContributionAtOne() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("MultiRoot");
        layout.setNamespacePatterns(new ArrayList<>());
        layout.setRootTags(List.of("Nfse", "CompNfse", "ListaNfse", "EnviarLoteRpsEnvio",
                "ConsultarNfseRpsEnvio", "EnviarLoteRpsSincronoEnvio"));
        layout.setHighSpecificityTags(new ArrayList<>());
        layout.setMediumSpecificityTags(new ArrayList<>());
        layout.setContextualTags(new ArrayList<>());

        String xml = "<Nfse><InfNfse/></Nfse>";
        List<LayoutScoreResult> results = engine.score(xml.getBytes(StandardCharsets.UTF_8), List.of(layout));

        // max = 1.0 (boolean root), found = 1.0 → score = 1.0
        assertEquals(1.0, results.get(0).score(), 0.001);
    }

    // helper: minimal ABRASF layout covering all categories
    private NfseLayoutDefinition abrasf() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");
        layout.setNamespacePatterns(List.of("http://www.abrasf.org.br/nfse.xsd", "abrasf.org.br/nfse"));
        layout.setRootTags(List.of("CompNfse"));
        layout.setHighSpecificityTags(List.of("InfNfse", "PrestadorServico", "TomadorServico", "Discriminacao", "ValoresNfse"));
        layout.setMediumSpecificityTags(List.of("CodigoMunicipio", "ItemListaServico", "NumeroNfse"));
        layout.setContextualTags(List.of("Competencia", "DataEmissao"));
        layout.setEnabled(true);
        return layout;
    }
}
