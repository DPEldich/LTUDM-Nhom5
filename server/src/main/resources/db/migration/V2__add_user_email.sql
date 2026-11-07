-- ==============================================================================
-- AlgoVisual Database Migration: V2 Add User Email
-- AV-PASSWORD-EMAIL-OTP
-- ==============================================================================

-- 1. Add nullable email column to users table
ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(255) NULL;
