-- ==============================================================================
-- AlgoVisual Database Migration: V1 Initial Schema
-- PROTOCOL_V1 §9, §8, OPERATION_SCHEMAS.md
-- ==============================================================================

-- 1. Users Table
CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username VARCHAR(32) NOT NULL UNIQUE CHECK (length(username) >= 3 AND length(username) <= 32 AND username ~ '^[a-zA-Z0-9._-]+$'),
    password_algo VARCHAR(32) NOT NULL DEFAULT 'PBKDF2WithHmacSHA256',
    password_iterations INT NOT NULL DEFAULT 600000 CHECK (password_iterations > 0),
    password_salt VARCHAR(64) NOT NULL CHECK (length(password_salt) > 0),
    password_hash VARCHAR(128) NOT NULL CHECK (length(password_hash) > 0),
    full_name VARCHAR(100) NOT NULL CHECK (length(trim(full_name)) >= 1 AND length(full_name) <= 100),
    gender VARCHAR(20) NOT NULL DEFAULT 'Chưa cập nhật' CHECK (gender IN ('Nam', 'Nữ', 'Khác', 'Chưa cập nhật')),
    dob DATE NULL CHECK (dob IS NULL OR dob <= CURRENT_DATE),
    password_changed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username_lower ON users (LOWER(username));

-- 2. Datasets Table
CREATE TABLE IF NOT EXISTS datasets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(10) NOT NULL CHECK (type IN ('GRAPH', 'CPU')),
    title VARCHAR(100) NOT NULL CHECK (length(trim(title)) >= 1 AND length(title) <= 100),
    description VARCHAR(1000) NOT NULL DEFAULT '' CHECK (length(description) <= 1000),
    visibility VARCHAR(10) NOT NULL DEFAULT 'PRIVATE' CHECK (visibility IN ('PRIVATE', 'PUBLIC')),
    canonical_data JSONB NOT NULL,
    config_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    version INT NOT NULL DEFAULT 1 CHECK (version > 0),
    usage_count BIGINT NOT NULL DEFAULT 0 CHECK (usage_count >= 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_datasets_type_visibility ON datasets (type, visibility);
CREATE INDEX IF NOT EXISTS idx_datasets_owner ON datasets (owner_id);

-- 3. Dataset Load Events Table
CREATE TABLE IF NOT EXISTS dataset_load_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dataset_id UUID NOT NULL REFERENCES datasets(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    idempotency_key VARCHAR(64) NOT NULL CHECK (length(idempotency_key) >= 1 AND length(idempotency_key) <= 64),
    loaded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_dataset_load_event UNIQUE (dataset_id, user_id, idempotency_key)
);

-- 4. Idempotency Records Table
CREATE TABLE IF NOT EXISTS idempotency_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operation VARCHAR(32) NOT NULL CHECK (length(operation) >= 1 AND length(operation) <= 32),
    idempotency_key VARCHAR(64) NOT NULL CHECK (length(idempotency_key) >= 1 AND length(idempotency_key) <= 64),
    payload_digest VARCHAR(64) NOT NULL CHECK (length(payload_digest) = 64),
    response_payload JSONB NOT NULL,
    status_code VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_idempotency_user_op_key UNIQUE (user_id, operation, idempotency_key)
);

CREATE INDEX IF NOT EXISTS idx_idempotency_expiry ON idempotency_records (expires_at);

-- 5. Explicit DML Permissions for algovisual_app
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'algovisual_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON users, datasets, dataset_load_events, idempotency_records TO algovisual_app;
    END IF;
END $$;
