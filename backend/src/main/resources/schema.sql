CREATE TABLE IF NOT EXISTS "user" (
    id BIGSERIAL PRIMARY KEY,
    "userName" VARCHAR(256),
    "userAccount" VARCHAR(256) NOT NULL,
    "userAvatar" VARCHAR(1024),
    gender SMALLINT,
    "userRole" VARCHAR(256) NOT NULL DEFAULT '0',
    "jobRole" VARCHAR(32),
    "userPassword" VARCHAR(512) NOT NULL,
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updateTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "isDelete" SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT uni_user_account UNIQUE ("userAccount")
);

ALTER TABLE "user" ADD COLUMN IF NOT EXISTS "jobRole" VARCHAR(32);

CREATE TABLE IF NOT EXISTS document (
    id BIGSERIAL PRIMARY KEY,
    "fileName" VARCHAR(512) NOT NULL,
    "fileType" VARCHAR(32) NOT NULL,
    "fileSize" BIGINT,
    "documentCode" VARCHAR(128),
    title VARCHAR(512),
    version VARCHAR(64),
    "pageCount" INTEGER,
    scanned SMALLINT NOT NULL DEFAULT 0,
    "ocrUsed" SMALLINT NOT NULL DEFAULT 0,
    "skippedImageCount" INTEGER NOT NULL DEFAULT 0,
    "blockCount" INTEGER NOT NULL DEFAULT 0,
    metadata TEXT,
    warnings TEXT,
    "plainText" TEXT,
    "userId" BIGINT,
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updateTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "isDelete" SMALLINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS document_block (
    id BIGSERIAL PRIMARY KEY,
    "documentId" BIGINT NOT NULL,
    "sortNo" INTEGER NOT NULL,
    type VARCHAR(32) NOT NULL,
    level INTEGER,
    "pageNo" INTEGER,
    "sectionNo" VARCHAR(64),
    text TEXT,
    cells TEXT,
    "isDelete" SMALLINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_document_block_document_id ON document_block ("documentId");
CREATE INDEX IF NOT EXISTS idx_document_code ON document ("documentCode");

CREATE EXTENSION IF NOT EXISTS vector;

ALTER TABLE document ADD COLUMN IF NOT EXISTS "vectorStatus" VARCHAR(32) NOT NULL DEFAULT 'pending';
ALTER TABLE document ADD COLUMN IF NOT EXISTS "chunkCount" INTEGER NOT NULL DEFAULT 0;
ALTER TABLE document ADD COLUMN IF NOT EXISTS "vectorizedAt" TIMESTAMP;

CREATE TABLE IF NOT EXISTS document_chunk (
    id BIGSERIAL PRIMARY KEY,
    "documentId" BIGINT NOT NULL,
    "parentId" BIGINT,
    "isParent" SMALLINT NOT NULL DEFAULT 0,
    "chunkIndex" INTEGER NOT NULL,
    content TEXT NOT NULL,
    "sectionNo" VARCHAR(64),
    "pageNo" INTEGER,
    metadata TEXT,
    embedding vector(1024),
    "sparseEmbedding" JSONB,
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "isDelete" SMALLINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_document_chunk_document_id ON document_chunk ("documentId");
CREATE INDEX IF NOT EXISTS idx_document_chunk_parent_id ON document_chunk ("parentId");
CREATE INDEX IF NOT EXISTS idx_document_chunk_embedding ON document_chunk USING hnsw (embedding vector_cosine_ops) WHERE embedding IS NOT NULL;

CREATE TABLE IF NOT EXISTS faq (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    question TEXT NOT NULL,
    answer TEXT NOT NULL,
    "documentCode" VARCHAR(128),
    embedding vector(1024),
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updateTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "isDelete" SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT uni_faq_code UNIQUE (code)
);

ALTER TABLE faq ADD COLUMN IF NOT EXISTS "updateTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE faq ADD COLUMN IF NOT EXISTS "documentCode" VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_faq_embedding ON faq USING hnsw (embedding vector_cosine_ops) WHERE embedding IS NOT NULL;

ALTER TABLE document ADD COLUMN IF NOT EXISTS "fileHash" VARCHAR(64);
ALTER TABLE document ADD COLUMN IF NOT EXISTS "sourcePath" VARCHAR(1024);
ALTER TABLE document ADD COLUMN IF NOT EXISTS "updateMessage" VARCHAR(512);
ALTER TABLE document_chunk ADD COLUMN IF NOT EXISTS version VARCHAR(64);

CREATE TABLE IF NOT EXISTS document_update_log (
    id BIGSERIAL PRIMARY KEY,
    "documentId" BIGINT,
    "documentCode" VARCHAR(128),
    "fileName" VARCHAR(512),
    "oldVersion" VARCHAR(64),
    "newVersion" VARCHAR(64),
    "fileHash" VARCHAR(64),
    action VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    message VARCHAR(1024),
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_document_update_log_code ON document_update_log ("documentCode");
CREATE INDEX IF NOT EXISTS idx_document_file_hash ON document ("fileHash");

CREATE TABLE IF NOT EXISTS chat_session (
    id BIGSERIAL PRIMARY KEY,
    "sessionId" VARCHAR(64) NOT NULL,
    "userId" BIGINT,
    title VARCHAR(512),
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updateTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "isDelete" SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT uni_chat_session UNIQUE ("sessionId")
);

CREATE TABLE IF NOT EXISTS chat_message (
    id BIGSERIAL PRIMARY KEY,
    "sessionId" VARCHAR(64) NOT NULL,
    "userId" BIGINT,
    role VARCHAR(32) NOT NULL,
    content TEXT NOT NULL,
    route VARCHAR(32),
    "traceId" VARCHAR(64),
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE chat_message ADD COLUMN IF NOT EXISTS "traceId" VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_chat_session_user ON chat_session ("userId", "updateTime");
CREATE INDEX IF NOT EXISTS idx_chat_message_session ON chat_message ("sessionId", id);

CREATE TABLE IF NOT EXISTS eval_case (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    question TEXT NOT NULL,
    category VARCHAR(32) NOT NULL,
    source VARCHAR(32) NOT NULL DEFAULT 'constructed',
    "documentCode" VARCHAR(128) NOT NULL,
    "sectionNo" VARCHAR(64),
    "goldSnippet" TEXT NOT NULL,
    "mustContain" TEXT NOT NULL,
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updateTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "isDelete" SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT uni_eval_case_code UNIQUE (code)
);

CREATE INDEX IF NOT EXISTS idx_eval_case_category ON eval_case (category);

CREATE TABLE IF NOT EXISTS document_job_role (
    id BIGSERIAL PRIMARY KEY,
    "documentId" BIGINT NOT NULL,
    "jobRole" VARCHAR(32) NOT NULL,
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uni_document_job_role UNIQUE ("documentId", "jobRole")
);

CREATE INDEX IF NOT EXISTS idx_document_job_role_job ON document_job_role ("jobRole");

CREATE TABLE IF NOT EXISTS eval_run (
    id BIGSERIAL PRIMARY KEY,
    status VARCHAR(32) NOT NULL,
    total INTEGER NOT NULL DEFAULT 0,
    finished INTEGER NOT NULL DEFAULT 0,
    "hitCount" INTEGER NOT NULL DEFAULT 0,
    "recallAt5" DOUBLE PRECISION,
    "denseRecallAt5" DOUBLE PRECISION,
    "sparseRecallAt5" DOUBLE PRECISION,
    "processRecall" DOUBLE PRECISION,
    "identifierRecall" DOUBLE PRECISION,
    "colloquialRecall" DOUBLE PRECISION,
    "denseIdentifierRecall" DOUBLE PRECISION,
    "reportJson" TEXT,
    message VARCHAR(1024),
    "createTime" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "finishTime" TIMESTAMP
);
