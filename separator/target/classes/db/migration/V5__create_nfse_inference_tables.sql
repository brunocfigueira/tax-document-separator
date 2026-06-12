CREATE TABLE nfse_layout_definition (
    id                    BIGSERIAL PRIMARY KEY,
    name                  VARCHAR(100) NOT NULL,
    namespace_patterns    TEXT,
    root_tags             TEXT,
    high_specificity_tags TEXT,
    medium_specificity_tags TEXT,
    contextual_tags       TEXT,
    layout_threshold      DOUBLE PRECISION,
    enabled               BOOLEAN NOT NULL DEFAULT true,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_nfse_layout_definition_name ON nfse_layout_definition(name);
CREATE INDEX idx_nfse_layout_definition_enabled ON nfse_layout_definition(enabled);

CREATE TABLE nfse_inference_config (
    id                   BIGSERIAL PRIMARY KEY,
    confidence_threshold DOUBLE PRECISION NOT NULL DEFAULT 0.70,
    enabled              BOOLEAN NOT NULL DEFAULT true,
    updated_at           TIMESTAMPTZ
);

CREATE TABLE nfse_inference_result (
    id                BIGSERIAL PRIMARY KEY,
    prefix            VARCHAR(100) NOT NULL,
    file_key          TEXT NOT NULL,
    original_type     VARCHAR(20) NOT NULL,
    final_type        VARCHAR(20),
    confidence_score  DOUBLE PRECISION,
    matched_layout_id BIGINT REFERENCES nfse_layout_definition(id) ON DELETE SET NULL,
    processed_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_nfse_inference_result_prefix     ON nfse_inference_result(prefix);
CREATE INDEX idx_nfse_inference_result_final_type ON nfse_inference_result(final_type);
