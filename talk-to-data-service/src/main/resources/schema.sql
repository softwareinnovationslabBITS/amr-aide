-- Talk to Data Service Database Schema (PostgreSQL 15+)
-- Dedicated persistent store for conversational sessions, multi-turn history, and agent traces.

CREATE TABLE IF NOT EXISTS ttd_conversation (
    id UUID PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    domain VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ttd_conv_user ON ttd_conversation(user_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS ttd_turn (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES ttd_conversation(id) ON DELETE CASCADE,
    turn_index INT NOT NULL,
    question TEXT NOT NULL,
    generated_sql TEXT,
    summary TEXT,
    result_columns JSONB,
    result_rows JSONB,
    context_info JSONB,
    elapsed_ms INT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ttd_turn_conv ON ttd_turn(conversation_id, turn_index ASC);

