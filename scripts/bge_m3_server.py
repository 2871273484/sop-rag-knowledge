"""Local BGE-M3 dual-vector server: dense 1024-d + sparse lexical weights."""

from __future__ import annotations

import os
from typing import Any

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")

MODEL_NAME = os.environ.get("BGE_M3_MODEL", "BAAI/bge-m3")
HOST = os.environ.get("BGE_M3_HOST", "127.0.0.1")
PORT = int(os.environ.get("BGE_M3_PORT", "8081"))

app = FastAPI(title="BGE-M3 dual embedding")
_model = None


class EmbedRequest(BaseModel):
    texts: list[str] = Field(min_length=1)
    batch_size: int = 8


def get_model():
    global _model
    if _model is None:
        from FlagEmbedding import BGEM3FlagModel
        import torch

        use_fp16 = torch.cuda.is_available()
        _model = BGEM3FlagModel(MODEL_NAME, use_fp16=use_fp16)
    return _model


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
        "cuda": torch.cuda.is_available(),
        "loaded": _model is not None,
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


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host=HOST, port=PORT)
