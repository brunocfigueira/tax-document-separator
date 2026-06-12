CREATE TABLE IF NOT EXISTS separation_status (
    id BIGSERIAL PRIMARY KEY,
    prefix VARCHAR(100) NOT NULL UNIQUE,
    file_name VARCHAR(255),
    status CHAR(1) NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NULL
);

CREATE INDEX IF NOT EXISTS idx_separation_status_prefix
    ON separation_status(prefix);

CREATE TABLE IF NOT EXISTS separation_totalizer (
    id BIGSERIAL PRIMARY KEY,
    prefix VARCHAR(100) NOT NULL,
    xml_type VARCHAR(20) NOT NULL,
    total BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NULL,
    CONSTRAINT uk_prefix_xml_type UNIQUE (prefix, xml_type)
);

CREATE INDEX IF NOT EXISTS idx_separation_totalizer_prefix
    ON separation_totalizer(prefix);
