-- ==============================================================================
-- AlgoVisual Database Migration: V3 Add Dataset Stars
-- DATASET-STAR-01
-- ==============================================================================

-- 1. Create dataset_stars Table
CREATE TABLE IF NOT EXISTS dataset_stars (
    dataset_id UUID NOT NULL REFERENCES datasets(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_dataset_stars PRIMARY KEY (dataset_id, user_id)
);

-- 2. Index on user_id for listing user starred datasets
CREATE INDEX IF NOT EXISTS idx_dataset_stars_user ON dataset_stars (user_id);

-- 3. Explicit DML Permissions for algovisual_app
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'algovisual_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON dataset_stars TO algovisual_app;
    END IF;
END $$;
