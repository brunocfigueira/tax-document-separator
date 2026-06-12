CREATE TABLE separation_status_new (
    id BIGSERIAL PRIMARY KEY,
    prefix VARCHAR(100) NOT NULL UNIQUE,
    status CHAR(1) NOT NULL,
    message TEXT NOT NULL,
    total_files BIGINT NOT NULL DEFAULT 0,
    time_spent BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NULL
);

INSERT INTO separation_status_new (
    id,
    prefix,
    status,
    message,
    total_files,
    time_spent,
    created_at,
    updated_at
)
SELECT
    id,
    prefix,
    status,
    message,
    0,
    0,
    created_at,
    updated_at
FROM separation_status;

SELECT setval(
    'separation_status_new_id_seq',
    GREATEST(COALESCE((SELECT MAX(id) FROM separation_status_new), 1), 1),
    true
);

DROP TABLE separation_status;
ALTER TABLE separation_status_new RENAME TO separation_status;

CREATE UNIQUE INDEX IF NOT EXISTS idx_separation_status_prefix
    ON separation_status(prefix);

CREATE INDEX IF NOT EXISTS idx_separation_status_status
    ON separation_status(status);
