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

SELECT id, "documentCode", "vectorStatus", "blockCount" FROM document WHERE "isDelete" = 0 ORDER BY id;
