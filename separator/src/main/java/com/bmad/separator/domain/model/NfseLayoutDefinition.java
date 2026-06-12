package com.bmad.separator.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Definição de padrões de identificação para um layout específico de NFS-e.
 *
 * Lista de atributos (namespaces, tags raiz, tags de especificidade) usados pelo TagScorerEngine
 * para calcular similaridade entre um XML UNKNOWN e este layout durante a fase 2.
 */
@Entity
@Table(name = "nfse_layout_definition", indexes = {
        @Index(name = "idx_nfse_layout_definition_enabled", columnList = "enabled")
})
@Getter
@Setter
@NoArgsConstructor
public class NfseLayoutDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nome descritivo do layout (ex: "RPS Intermediário RJ", "ISS.Net SP"). */
    @Column(nullable = false, length = 100)
    private String name;

    /** Padrões de namespace esperados neste layout (ex: "http://...nfse..."). */
    @Convert(converter = StringListConverter.class)
    @Column(name = "namespace_patterns", columnDefinition = "TEXT")
    private List<String> namespacePatterns;

    /** Tags raiz esperadas (ex: "rps", "lote_rps", "NotaFiscal"). */
    @Convert(converter = StringListConverter.class)
    @Column(name = "root_tags", columnDefinition = "TEXT")
    private List<String> rootTags;

    /** Tags altamente específicas: presença forte indica aderência a este layout. */
    @Convert(converter = StringListConverter.class)
    @Column(name = "high_specificity_tags", columnDefinition = "TEXT")
    private List<String> highSpecificityTags;

    /** Tags moderadamente específicas: presença aumenta score. */
    @Convert(converter = StringListConverter.class)
    @Column(name = "medium_specificity_tags", columnDefinition = "TEXT")
    private List<String> mediumSpecificityTags;

    /** Tags contextuais genéricas: presença contribui minimamente. */
    @Convert(converter = StringListConverter.class)
    @Column(name = "contextual_tags", columnDefinition = "TEXT")
    private List<String> contextualTags;

    /** Score mínimo esperado (0–1) para considerar um match com este layout; null = usar threshold global. */
    @Column(name = "layout_threshold")
    private Double layoutThreshold;

    /** Se false, este layout é ignorado durante inferência. */
    @Column(nullable = false)
    private boolean enabled = true;

    /** Instante de criação. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Instante da última atualização. */
    @Column(name = "updated_at")
    private Instant updatedAt;

    /**
     * Inicializa listas vazias em vez de null após load do JPA.
     * Previne NullPointerException ao iterar/adicionar tags após fetch.
     */
    @PostLoad
    void initializeNullLists() {
        if (namespacePatterns == null) namespacePatterns = new ArrayList<>();
        if (rootTags == null) rootTags = new ArrayList<>();
        if (highSpecificityTags == null) highSpecificityTags = new ArrayList<>();
        if (mediumSpecificityTags == null) mediumSpecificityTags = new ArrayList<>();
        if (contextualTags == null) contextualTags = new ArrayList<>();
    }
}
