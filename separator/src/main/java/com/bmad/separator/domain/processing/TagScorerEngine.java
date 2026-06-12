package com.bmad.separator.domain.processing;

import com.bmad.separator.domain.model.NfseLayoutDefinition;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Motor de pontuação de layouts NFS-e contra XMLs desconhecidos (fase 2).
 *
 * Calcula similaridade entre um XML e cada layout habilitado com base em presença de
 * namespaces, tags raiz, tags de alta/média/baixa especificidade.
 * Score ponderado: 0–1, onde 1 = match perfeito com layout.
 */
@Service
public class TagScorerEngine {

    /** Peso de namespace patterns (presença de namespace esperado). */
    private static final double WEIGHT_NAMESPACE   = 1.0;
    /** Peso de root tags (presença de tag raiz esperada). */
    private static final double WEIGHT_ROOT        = 1.0;
    /** Peso de tags altamente específicas (indicadores fortes). */
    private static final double WEIGHT_HIGH        = 0.7;
    /** Peso de tags moderadamente específicas. */
    private static final double WEIGHT_MEDIUM      = 0.5;
    /** Peso de tags contextuais genéricas (baixa especificidade). */
    private static final double WEIGHT_CONTEXTUAL  = 0.3;

    /**
     * Calcula e ordena scores de similaridade para cada layout.
     *
     * Processa XML (normaliza encoding, remove namespace prefixes) e compara contra
     * definições de padrão de cada layout. Retorna lista ordenada (melhor primeiro).
     *
     * @param xmlBytes conteúdo do arquivo XML
     * @param layouts lista de definições de layout para comparar
     * @return lista de LayoutScoreResult ordenada por score descente
     */
    public List<LayoutScoreResult> score(byte[] xmlBytes, List<NfseLayoutDefinition> layouts) {
        String content;
        try {
            content = new String(xmlBytes, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            // strip namespace prefixes: <ns0:Tag> → <Tag>, </ns0:Tag> → </Tag>
            content = content.replaceAll("<(/?)[a-z_][a-z0-9_.-]*:", "<$1");
        } catch (Exception e) {
            content = "";
        }
        final String xml = content;
        return layouts.stream()
                .map(layout -> new LayoutScoreResult(layout, computeScore(xml, layout)))
                .sorted(Comparator.comparingDouble(LayoutScoreResult::score).reversed()
                        .thenComparing(r -> Optional.ofNullable(r.layout().getId()).orElse(Long.MAX_VALUE)))
                .toList();
    }

    /**
     * Calcula score normalizado de similaridade entre XML e um layout.
     *
     * Conta tags presentes ponderadas pelo tipo (namespace, root, high, medium, contextual)
     * e divide pelo peso máximo possível para este layout (0–1).
     *
     * @param content XML normalizado em minúsculas
     * @param layout definição de padrões
     * @return score 0–1 (0 se erro ou nenhuma tag)
     */
    private double computeScore(String content, NfseLayoutDefinition layout) {
        try {
            double maxWeight = computeMaxWeight(layout);
            if (maxWeight == 0.0) return 0.0;

            double found = 0.0;
            found += countMatches(content, layout.getNamespacePatterns(), s -> s.toLowerCase(Locale.ROOT)) * WEIGHT_NAMESPACE;
            found += (countMatches(content, layout.getRootTags(), s -> "<" + s.toLowerCase(Locale.ROOT)) > 0 ? 1.0 : 0.0) * WEIGHT_ROOT;
            found += countMatches(content, layout.getHighSpecificityTags(), s -> "<" + s.toLowerCase(Locale.ROOT)) * WEIGHT_HIGH;
            found += countMatches(content, layout.getMediumSpecificityTags(), s -> "<" + s.toLowerCase(Locale.ROOT)) * WEIGHT_MEDIUM;
            found += countMatches(content, layout.getContextualTags(),       s -> "<" + s.toLowerCase(Locale.ROOT)) * WEIGHT_CONTEXTUAL;

            return found / maxWeight;
        } catch (Exception e) {
            return 0.0;
        }
    }

    /**
     * Conta quantos padrões aparecem no XML (após transformação).
     *
     * @param content XML normalizado
     * @param patterns lista de padrões a procurar
     * @param transform função para adaptar padrão antes de buscar (ex: adicionar <)
     * @return contagem
     */
    private long countMatches(String content, List<String> patterns, Function<String, String> transform) {
        if (patterns == null || patterns.isEmpty()) return 0L;
        return patterns.stream()
                .filter(p -> p != null && !p.isBlank())
                .filter(p -> content.contains(transform.apply(p)))
                .count();
    }

    /**
     * Calcula peso máximo possível para este layout (se todas as tags estivessem presentes).
     *
     * @param layout definição
     * @return peso máximo
     */
    private double computeMaxWeight(NfseLayoutDefinition layout) {
        return sizeOf(layout.getNamespacePatterns())                          * WEIGHT_NAMESPACE
             + (sizeOf(layout.getRootTags()) > 0 ? 1.0 : 0.0)               * WEIGHT_ROOT
             + sizeOf(layout.getHighSpecificityTags())                        * WEIGHT_HIGH
             + sizeOf(layout.getMediumSpecificityTags())                      * WEIGHT_MEDIUM
             + sizeOf(layout.getContextualTags())                             * WEIGHT_CONTEXTUAL;
    }

    /**
     * Tamanho seguro de lista (0 se null).
     */
    private int sizeOf(List<String> list) {
        return list == null ? 0 : list.size();
    }
}
