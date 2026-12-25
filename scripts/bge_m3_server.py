"""Local BGE-M3 dual-vector server and bge-reranker-v2-m3 cross-encoder."""

from __future__ import annotations

import os
from typing import Any

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")

MODEL_NAME = os.environ.get("BGE_M3_MODEL", "BAAI/bge-m3")
_MODEL_ROOT = os.path.join(os.path.dirname(os.path.dirname(__file__)), ".cache", "models")
_LOCAL_RERANK_CANDIDATES = [
    os.path.join(_MODEL_ROOT, "bge-reranker-v2-m3-ms"),
    os.path.join(_MODEL_ROOT, "bge-reranker-v2-m3"),
]


def _complete_rerank_dir(path: str) -> bool:
    weight = os.path.join(path, "model.safetensors")
    tokenizer = os.path.join(path, "tokenizer.json")
    return os.path.isfile(weight) and os.path.getsize(weight) > 2_000_000_000 and os.path.isfile(tokenizer) and os.path.getsize(tokenizer) > 16_000_000


_LOCAL_RERANK = next((path for path in _LOCAL_RERANK_CANDIDATES if _complete_rerank_dir(path)), "")
RERANK_NAME = os.environ.get(
    "BGE_RERANK_MODEL",
    _LOCAL_RERANK or "BAAI/bge-reranker-v2-m3",
)
def _cuda_available() -> bool:
    try:
        import torch
        return bool(torch.cuda.is_available())
    except Exception:
        return False


RERANK_DEVICE = os.environ.get("BGE_RERANK_DEVICE", "cuda" if _cuda_available() else "cpu")
RERANK_FP16 = os.environ.get(
    "BGE_RERANK_FP16",
    "1" if RERANK_DEVICE.startswith("cuda") else "0",
).strip().lower() not in {"0", "false", "no"}
if RERANK_DEVICE == "cpu":
    RERANK_FP16 = False
HOST = os.environ.get("BGE_M3_HOST", "127.0.0.1")
PORT = int(os.environ.get("BGE_M3_PORT", "8081"))

app = FastAPI(title="BGE-M3 dual embedding")
_model = None
_reranker = None


class EmbedRequest(BaseModel):
    texts: list[str] = Field(min_length=1)
    batch_size: int = 8


class RerankRequest(BaseModel):
    query: str
    passages: list[str] = Field(min_length=1)


def get_model():
    global _model
    if _model is None:
        from FlagEmbedding import BGEM3FlagModel
        import torch

        use_fp16 = torch.cuda.is_available()
        _model = BGEM3FlagModel(MODEL_NAME, use_fp16=use_fp16)
    return _model


def rerank_ready() -> bool:
    if os.path.isdir(RERANK_NAME):
        return os.path.isfile(os.path.join(RERANK_NAME, "model.safetensors")) or os.path.isfile(
            os.path.join(RERANK_NAME, "pytorch_model.bin")
        )
    cache_root = os.environ.get("HUGGINGFACE_HUB_CACHE") or os.environ.get("HF_HOME") or ""
    snapshot_glob = os.path.join(cache_root, "models--BAAI--bge-reranker-v2-m3", "snapshots")
    if os.path.isdir(snapshot_glob):
        for name in os.listdir(snapshot_glob):
            folder = os.path.join(snapshot_glob, name)
            if os.path.isfile(os.path.join(folder, "model.safetensors")) or os.path.isfile(
                os.path.join(folder, "pytorch_model.bin")
            ):
                return True
    return False


def get_reranker():
    global _reranker
    if _reranker is None:
        if not rerank_ready():
            raise HTTPException(status_code=503, detail="bge-reranker-v2-m3 权重尚未就绪")
        from FlagEmbedding import FlagReranker

        _reranker = FlagReranker(
            RERANK_NAME,
            use_fp16=RERANK_FP16,
            devices=RERANK_DEVICE,
            normalize=True,
        )
    return _reranker


def to_sparse(weights: dict[Any, Any]) -> dict[str, float]:
    sparse: dict[str, float] = {}
    for key, value in (weights or {}).items():
        score = float(value)
        if score == 0:
            continue
        sparse[str(key)] = score
    return sparse


@app.get("/health")
def health():
    import torch

    return {
        "ok": True,
        "model": MODEL_NAME,
        "rerankModel": RERANK_NAME,
        "cuda": torch.cuda.is_available(),
        "loaded": _model is not None,
        "rerankerLoaded": _reranker is not None,
        "rerankDevice": RERANK_DEVICE,
        "rerankFp16": RERANK_FP16,
    }


@app.post("/embed")
def embed(req: EmbedRequest):
    texts = [text if text is not None else "" for text in req.texts]
    if any(not str(text).strip() for text in texts):
        raise HTTPException(status_code=400, detail="texts 不能为空")
    model = get_model()
    encoded = model.encode(
        texts,
        batch_size=max(1, req.batch_size),
        return_dense=True,
        return_sparse=True,
        return_colbert_vecs=False,
    )
    dense_vecs = encoded["dense_vecs"]
    sparse_vecs = encoded["lexical_weights"]
    data = []
    for dense, sparse in zip(dense_vecs, sparse_vecs, strict=True):
        data.append(
            {
                "dense": [float(x) for x in dense.tolist()],
                "sparse": to_sparse(sparse),
            }
        )
    return {
        "model": "bge-m3",
        "dimensions": 1024,
        "data": data,
    }


@app.post("/rerank")
def rerank(req: RerankRequest):
    query = (req.query or "").strip()
    if not query:
        raise HTTPException(status_code=400, detail="query 不能为空")
    passages = [text if text is not None else "" for text in req.passages]
    if any(not str(text).strip() for text in passages):
        raise HTTPException(status_code=400, detail="passages 不能为空")
    reranker = get_reranker()
    pairs = [[query, passage] for passage in passages]
    raw = reranker.compute_score(pairs, normalize=True)
    if isinstance(raw, (int, float)):
        scores = [float(raw)]
    else:
        scores = [float(item) for item in raw]
    if len(scores) != len(passages):
        raise HTTPException(status_code=500, detail="rerank 返回数量不匹配")
    return {
        "model": "bge-reranker-v2-m3",
        "scores": scores,
    }


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host=HOST, port=PORT)
