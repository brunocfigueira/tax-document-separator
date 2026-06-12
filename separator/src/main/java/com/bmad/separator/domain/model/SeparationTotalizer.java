package com.bmad.separator.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Agregação de contagem de arquivos por tipo de documento (totalizador da fase 1).
 *
 * Um registro por (prefix, xmlType) permite consulta rápida: "quantos NFe foram processados para este prefixo?".
 */
@Entity
@Table(name = "separation_totalizer",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_prefix_xml_type", columnNames = {"prefix", "xml_type"})
        },
        indexes = {
                @Index(name = "idx_separation_totalizer_prefix", columnList = "prefix")
})
@Getter
@Setter
@NoArgsConstructor
public class SeparationTotalizer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Prefixo (cliente/lote). */
    @Column(nullable = false, length = 100)
    private String prefix;
    /** Tipo de documento (ex: "nfe", "nfse", "cte", "efd", "unknown"). */
    @Column(name = "xml_type", nullable = false, length = 20)
    private String xmlType;
    /** Quantidade de arquivos classificados com este tipo. */
    @Column(nullable = false)
    private long total;
    /** Instante de criação. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    /** Instante da última atualização (upsert do totalizador). */
    @Column(name = "updated_at")
    private Instant updatedAt;

}


