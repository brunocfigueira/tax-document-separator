package com.bmad.separator.domain.enums;

/**
 * Tipos de documentos fiscais suportados pela aplicação.
 *
 * Cada tipo é identificado por uma pasta de organização e um rótulo XML correspondente.
 */
public enum DocumentType {
    /** Nota Fiscal Eletrônica (modelo 55). */
    NFE("nfe", "nfe"),
    /** Nota Fiscal Consumidor Eletrônica (modelo 65). */
    NFCE("nfce", "nfce"),
    /** Conhecimento de Transporte Eletrônico. */
    CTE("cte", "cte"),
    /** Conhecimento de Transporte Eletrônico para Outros Serviços. */
    CTEOS("cteos", "cteos"),
    /** Cupom Fiscal Eletrônico (SAT). */
    CFE("cfe", "cfe"),
    /** Nota Fiscal de Serviço Eletrônica. */
    NFSE("nfse", "nfse"),
    /** Sistema de Escrituração Fiscal Digital de Contribuições. */
    ESOCIAL("esocial", "esocial"),
    /** Escrituração Fiscal Digital (obrigação acessória). */
    EFD("efd", "efd"),
    /** Manifesto Eletrônico de Documentos Fiscais (modelo 58). */
    MDFE("mdfe", "mdfe"),
    /** Documento não identificado como tipo fiscal conhecida. */
    UNKNOWN("unknown", "unknown");

    private final String folder;
    private final String xmlType;

    DocumentType(String folder, String xmlType) {
        this.folder = folder;
        this.xmlType = xmlType;
    }

    /**
     * Retorna o nome da pasta de organização para este tipo de documento.
     */
    public String folder() {
        return folder;
    }

    /**
     * Retorna o identificador XML/tipo deste documento.
     */
    public String xmlType() {
        return xmlType;
    }
}

