-- ==============================================================================
-- AlgoVisual Database Migration: V4 Add Account Usages
-- ACCOUNT-USAGE-01
-- ==============================================================================

-- 1. Create account_usages Table
CREATE TABLE IF NOT EXISTS account_usages (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    run_id UUID NOT NULL,
    algorithm_type VARCHAR(20) NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_account_usages PRIMARY KEY (user_id, run_id)
);

-- 2. Index on (user_id, completed_at) for efficient range queries and window aggregation
CREATE INDEX IF NOT EXISTS idx_account_usages_user_time ON account_usages (user_id, completed_at);

-- 3. Explicit DML Permissions for algovisual_app
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'algovisual_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON account_usages TO algovisual_app;
    END IF;
END $$;
