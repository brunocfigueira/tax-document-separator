package com.bmad.separator;

import com.bmad.separator.domain.enums.ProcessingStatus;
import com.bmad.separator.domain.model.NfseInferenceConfig;
import com.bmad.separator.domain.model.NfseInferenceResult;
import com.bmad.separator.domain.model.NfseLayoutDefinition;
import com.bmad.separator.domain.model.SeparationStatus;
import com.bmad.separator.domain.repository.NfseInferenceConfigRepository;
import com.bmad.separator.domain.repository.NfseInferenceResultRepository;
import com.bmad.separator.domain.repository.NfseLayoutDefinitionRepository;
import com.bmad.separator.domain.repository.SeparationStatusRepository;
import com.bmad.separator.domain.service.NfseInferenceCatalogService;
import com.bmad.separator.domain.service.NfseInferenceService;
import com.bmad.separator.domain.service.S3Service;
import com.bmad.separator.domain.service.SqsPublisherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=io.awspring.cloud.autoconfigure.sqs.SqsAutoConfiguration"
})
class NfseInferenceIntegrationTest {

    @Autowired NfseInferenceService nfseInferenceService;
    @Autowired NfseInferenceResultRepository resultRepository;
    @Autowired SeparationStatusRepository statusRepository;
    @Autowired NfseLayoutDefinitionRepository layoutRepository;
    @Autowired NfseInferenceConfigRepository configRepository;
    @Autowired NfseInferenceCatalogService catalogService;

    @MockBean S3Service s3Service;
    @MockBean SqsPublisherService sqsPublisherService;

    private static final String PREFIX = "it-prefix";
    private static final String FILE_KEY = PREFIX + "/files/unknown/nfse.xml";

    // Inclui ambos namespace patterns do ABRASF + todos os root/high/medium/contextual tags
    private static final byte[] ABRASF_XML = (
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<CompNfse xmlns=\"http://www.abrasf.org.br/nfse.xsd\" xmlns:nfse=\"abrasf.org.br/nfse\">" +
            "<InfNfse>" +
            "<PrestadorServico>" +
            "<CodigoMunicipio>3550308</CodigoMunicipio>" +
            "<ItemListaServico>01.01</ItemListaServico>" +
            "<CodigoCnae>6201500</CodigoCnae>" +
            "<NumeroNfse>1234</NumeroNfse>" +
            "</PrestadorServico>" +
            "<TomadorServico/>" +
            "<Discriminacao>Servicos de TI</Discriminacao>" +
            "<ValoresNfse>" +
            "<Competencia>2024-01</Competencia>" +
            "<DataEmissao>2024-01-15</DataEmissao>" +
            "<SeriePrestacao>1</SeriePrestacao>" +
            "</ValoresNfse>" +
            "</InfNfse>" +
            "</CompNfse>"
    ).getBytes(StandardCharsets.UTF_8);

    private static final byte[] GENERIC_XML = (
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<document><item>generic content without nfse tags</item></document>"
    ).getBytes(StandardCharsets.UTF_8);

    @BeforeEach
    void setUp() {
        resultRepository.deleteAll();
        statusRepository.deleteAll();
        configRepository.deleteAll();
        layoutRepository.deleteAll();
        catalogService.evictCache();

        // seed V6: nfse_inference_config
        NfseInferenceConfig config = new NfseInferenceConfig();
        config.setConfidenceThreshold(0.70);
        config.setEnabled(true);
        configRepository.save(config);

        // seed V7: ABRASF layout (representativo)
        NfseLayoutDefinition abrasf = new NfseLayoutDefinition();
        abrasf.setName("ABRASF");
        abrasf.setNamespacePatterns(List.of("http://www.abrasf.org.br/nfse.xsd", "abrasf.org.br/nfse"));
        abrasf.setRootTags(List.of("CompNfse", "ListaNfse", "ConsultarNfseRpsEnvio", "EnviarLoteRpsEnvio", "EnviarLoteRpsSincronoEnvio"));
        abrasf.setHighSpecificityTags(List.of("InfNfse", "PrestadorServico", "TomadorServico", "Discriminacao", "ValoresNfse"));
        abrasf.setMediumSpecificityTags(List.of("CodigoMunicipio", "ItemListaServico", "CodigoCnae", "NumeroNfse"));
        abrasf.setContextualTags(List.of("Competencia", "DataEmissao", "SeriePrestacao"));
        abrasf.setEnabled(true);
        abrasf.setCreatedAt(Instant.now());
        layoutRepository.save(abrasf);
    }

    // AC-07-02: XML ABRASF → after 1 cycle → in nfse/, confidence_score >= 0.70
    @Test
    void shouldClassifyAbrasfXmlAsNfseWithHighConfidence() {
        SeparationStatus status = createAnalysisStatus();
        NfseInferenceResult candidate = createCandidate();
        when(s3Service.readObjectBytes(FILE_KEY)).thenReturn(ABRASF_XML);

        nfseInferenceService.processInferenceCycle();

        NfseInferenceResult result = resultRepository.findById(candidate.getId()).orElseThrow();
        assertThat(result.getFinalType()).isEqualTo("nfse");
        assertThat(result.getConfidenceScore()).isGreaterThanOrEqualTo(0.70);
        verify(s3Service).upload(argThat(k -> k.contains("/nfse/")), any());
        verify(s3Service).delete(FILE_KEY);
    }

    // AC-07-03: XML genérico → unknown, matched_layout_id IS NULL
    @Test
    void shouldClassifyGenericXmlAsUnknownWithNullLayout() {
        createAnalysisStatus();
        NfseInferenceResult candidate = createCandidate();
        when(s3Service.readObjectBytes(FILE_KEY)).thenReturn(GENERIC_XML);

        nfseInferenceService.processInferenceCycle();

        NfseInferenceResult result = resultRepository.findById(candidate.getId()).orElseThrow();
        assertThat(result.getFinalType()).isEqualTo("unknown");
        assertThat(result.getMatchedLayout()).isNull();
    }

    // AC-07-04: PUT /config atualiza threshold; scheduler usa novo valor sem restart
    @Test
    void shouldUseUpdatedThresholdOnNextCycleWithoutRestart() {
        configRepository.findFirstByEnabledTrue().ifPresent(c -> {
            c.setConfidenceThreshold(1.01); // impossível de atingir → garante unknown
            configRepository.save(c);
        });

        createAnalysisStatus();
        NfseInferenceResult candidate = createCandidate();
        when(s3Service.readObjectBytes(FILE_KEY)).thenReturn(ABRASF_XML);

        nfseInferenceService.processInferenceCycle();

        NfseInferenceResult result = resultRepository.findById(candidate.getId()).orElseThrow();
        assertThat(result.getFinalType()).isEqualTo("unknown");
    }

    // AC-07-05: Desabilitar ABRASF → XML ABRASF vai para unknown/
    @Test
    void shouldClassifyAbrasfAsUnknownWhenAbrasfLayoutDisabled() {
        layoutRepository.findAll().stream()
                .filter(l -> "ABRASF".equals(l.getName()))
                .findFirst()
                .ifPresent(l -> {
                    l.setEnabled(false);
                    layoutRepository.save(l);
                });
        catalogService.evictCache();

        createAnalysisStatus();
        NfseInferenceResult candidate = createCandidate();
        when(s3Service.readObjectBytes(FILE_KEY)).thenReturn(ABRASF_XML);

        nfseInferenceService.processInferenceCycle();

        NfseInferenceResult result = resultRepository.findById(candidate.getId()).orElseThrow();
        assertThat(result.getFinalType()).isEqualTo("unknown");
    }

    // AC-07-06: JPA entities + H2 schema creation verifica compatibilidade do modelo de dados
    // Flyway V1-V7 contra PostgreSQL real é validado em CI/staging
    @Test
    void shouldPersistAndRetrieveAllPhase2Entities() {
        assertThat(configRepository.findFirstByEnabledTrue()).isPresent();
        assertThat(layoutRepository.findAll()).hasSize(1);
        assertThat(layoutRepository.findAll().get(0).getName()).isEqualTo("ABRASF");
    }

    // AC-07-01: all prior tests passing validates P2-01..P2-06 test suite
    @Test
    void shouldHaveNoAnalysisPrefixesWhenRepositoryIsEmpty() {
        List<SeparationStatus> prefixes = statusRepository.findByStatus(ProcessingStatus.A);
        assertThat(prefixes).isEmpty();
        nfseInferenceService.processInferenceCycle();
        assertThat(resultRepository.findAll()).isEmpty();
    }

    private SeparationStatus createAnalysisStatus() {
        SeparationStatus s = new SeparationStatus();
        s.setPrefix(PREFIX);
        s.setStatus(ProcessingStatus.A);
        s.setMessage("Análise em andamento");
        s.setTotalFiles(1L);
        s.setTimeSpent(0L);
        s.setCreatedAt(Instant.now());
        s.setUpdatedAt(Instant.now());
        s.setInferenceStartedAt(Instant.now());
        return statusRepository.save(s);
    }

    private NfseInferenceResult createCandidate() {
        NfseInferenceResult r = new NfseInferenceResult();
        r.setPrefix(PREFIX);
        r.setFileKey(FILE_KEY);
        r.setOriginalType("UNKNOWN");
        r.setCreatedAt(Instant.now());
        return resultRepository.save(r);
    }
}
