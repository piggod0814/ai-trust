"""
本地指纹服务 —— 队友 FastAPI 服务的离线替身（仅供开发自测，不参与交付）

【为什么有这个目录】
队友的指纹服务跑在他自己电脑上，经 cpolar 隧道暴露。他电脑一关，隧道域名就失效，
本机后端的「上传存证 / 查证」两条链路立刻断掉，单人无法实验。
本服务在本机复刻同一个接口协议，让后端可以独立跑通全链路。

【协议依据】2026-10-28 对队友服务 v2.0.0 的实测抓包：
  POST /api/fingerprint   multipart/form-data
    参数：file_a（图）、file_b、text、text_b
    传 1 个 → action = "fingerprint"
    传 2 个 → action = "compare"，额外返回 similarity

【两个必须对齐的细节】
1. 字节序：vector_hex 是 **小端** float32。Java 端 VectorMath 按小端解析，
   用大端解出来是 nan。这里用 numpy 的 '<f4' 显式指定，不依赖机器字节序。
2. 归一化：服务端输出的向量已做 L2 归一化（norm = 1.0），余弦相似度即点积。
   若漏掉这一步，相似度会整体偏移，阈值 0.8726 直接失效。

【和队友服务的差异（诚实说明）】
- 模型权重同为 openai/clip-vit-base-patch32，但推理后端若与队友不同（torch 版本、
  CPU 指令集），向量末位可能有 1e-6 级浮点差异 → SHA-256 摘要不同。
  影响：同一条内容在本机重算，链上按 fingerprintKey 查不到（key 变了），
  但按向量相似度检索仍能匹配（相似度 0.9999+）。自测够用，不要拿它跟队友的数据混用。
- 队友服务首次调用要 13～26 秒（懒加载）；本服务启动即预热，之后每次约 1～3 秒。
"""

import os
import io
import time
import threading
import traceback
from contextlib import asynccontextmanager

# 必须在 import transformers 之前设置，否则 huggingface_hub 已经固定了 endpoint
os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")
os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")
os.environ.setdefault("TOKENIZERS_PARALLELISM", "false")

import numpy as np
from PIL import Image
from fastapi import FastAPI, UploadFile, File, Form
from fastapi.responses import JSONResponse, HTMLResponse

MODEL_ID = "openai/clip-vit-base-patch32"
MODEL_TAG = "openai/clip-vit-base-patch32-512d"
DIM = 512
THRESHOLD = 0.8726
STRONG_THRESHOLD = 0.93

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
# 权重放在普通目录而不是 HF 缓存里：缓存目录带 hash 子目录 + 符号链接，
# 在 Windows 上容易出「文件明明在，库说找不到」的问题。普通目录最省事。
MODEL_DIR = os.path.join(BASE_DIR, "models", "clip-vit-base-patch32")

_state = {"model": None, "processor": None, "loaded": False, "error": None, "seconds": None}
_lock = threading.Lock()


def load_model():
    """后台线程预热模型。启动即加载，避免第一次请求等 20 秒。"""
    t0 = time.time()
    if not os.path.isdir(MODEL_DIR):
        with _lock:
            _state["error"] = f"模型目录不存在：{MODEL_DIR}"
        print(f"[fingerprint] 模型目录不存在：{MODEL_DIR}，请按 说明.txt 重新下载权重", flush=True)
        return
    try:
        import torch
        from transformers import CLIPModel, CLIPProcessor

        model = CLIPModel.from_pretrained(MODEL_DIR)
        model.eval()
        processor = CLIPProcessor.from_pretrained(MODEL_DIR)

        # 关掉梯度，CPU 推理能快 20% 左右
        for p in model.parameters():
            p.requires_grad_(False)

        with _lock:
            _state.update(model=model, processor=processor, loaded=True,
                          seconds=round(time.time() - t0, 1))
        print(f"[fingerprint] 模型加载完成，耗时 {_state['seconds']}s", flush=True)
    except Exception as e:  # noqa: BLE001
        with _lock:
            _state["error"] = f"{type(e).__name__}: {e}"
        print("[fingerprint] 模型加载失败：", traceback.format_exc(), flush=True)


@asynccontextmanager
async def lifespan(_app):
    threading.Thread(target=load_model, daemon=True).start()
    yield


app = FastAPI(title="本地指纹服务（队友服务替身）", lifespan=lifespan)


def _to_hex_le(vec: np.ndarray) -> str:
    """float32 小端字节 → 十六进制字符串（4096 字符）"""
    return vec.astype("<f4").tobytes().hex()


def _l2(vec: np.ndarray) -> np.ndarray:
    n = float(np.linalg.norm(vec))
    return vec if n == 0 else (vec / n).astype(np.float32)


def _take_tensor(out):
    """把 get_*_features 的各种返回形态统一成张量。

    transformers 4.x 返回纯 Tensor，5.x 改成返回 BaseModelOutputWithPooling 或 tuple，
    这里逐个形态兜住，避免因库版本差异在这里崩掉。
    """
    import torch

    if isinstance(out, torch.Tensor):
        return out
    if isinstance(out, (tuple, list)):
        for x in out:
            if isinstance(x, torch.Tensor):
                return x
    for attr in ("pooler_output", "image_embeds", "text_embeds", "last_hidden_state"):
        v = getattr(out, attr, None)
        if isinstance(v, torch.Tensor):
            return v
    raise RuntimeError(f"无法从 {type(out).__name__} 中取出向量")


def _project(model, modality: str, inputs) -> "torch.Tensor":
    """走到投影层之后的 512 维特征。

    不走 get_*_features 而拆成「编码器 → 投影层」两步，是因为投影层是 CLIP 对齐图文空间的
    关键一步，跳过它拿到的是 768 维中间表示，维度校验会拦住，但用错时不会报错只会算出垃圾相似度。
    """
    if modality == "image":
        pooled = model.vision_model(pixel_values=inputs["pixel_values"]).pooler_output
        return model.visual_projection(pooled)
    pooled = model.text_model(input_ids=inputs["input_ids"],
                             attention_mask=inputs["attention_mask"]).pooler_output
    return model.text_projection(pooled)


def _fingerprint_image(raw: bytes) -> np.ndarray:
    import torch

    with _lock:
        model, processor = _state["model"], _state["processor"]
    img = Image.open(io.BytesIO(raw)).convert("RGB")
    inputs = processor(images=img, return_tensors="pt")
    with torch.no_grad():
        try:
            feats = _project(model, "image", inputs)
        except Exception:  # noqa: BLE001 兼容库版本差异
            feats = _take_tensor(model.get_image_features(pixel_values=inputs["pixel_values"]))
    return _check_and_l2(feats, "image")


def _fingerprint_text(text: str) -> np.ndarray:
    import torch

    with _lock:
        model, processor = _state["model"], _state["processor"]
    inputs = processor(text=[text], return_tensors="pt", padding=True, truncation=True)
    with torch.no_grad():
        try:
            feats = _project(model, "text", inputs)
        except Exception:  # noqa: BLE001
            feats = _take_tensor(model.get_text_features(
                input_ids=inputs["input_ids"], attention_mask=inputs["attention_mask"]))
    return _check_and_l2(feats, "text")


def _check_and_l2(feats, kind: str) -> np.ndarray:
    """维度必须等于 512，否则宁可报错也不能把错向量写进链里。"""
    arr = feats[0].detach().cpu().numpy().astype(np.float32)
    if arr.shape[0] != DIM:
        raise RuntimeError(f"{kind} 特征维度 {arr.shape[0]}，期望 {DIM}："
                           f"模型或投影层用错了，拒绝输出脏指纹")
    return _l2(arr)


def _err(code: int, msg: str, http_status: int = 400):
    return JSONResponse(status_code=http_status,
                        content={"code": code, "msg": msg, "data": None})


@app.get("/api/health")
def health():
    return {
        "status": "ok" if _state["loaded"] else ("error" if _state["error"] else "loading"),
        "model_loaded": _state["loaded"],
        "model": MODEL_TAG,
        "dim": DIM,
        "load_seconds": _state["seconds"],
        "error": _state["error"],
    }


@app.get("/", response_class=HTMLResponse)
def index():
    h = health()
    color = {"ok": "#1a7f37", "loading": "#9a6700", "error": "#cf222e"}[h["status"]]
    return f"""<!doctype html><meta charset="utf-8">
<title>本地指纹服务</title>
<body style="font-family:system-ui,'Microsoft YaHei';max-width:640px;margin:60px auto;line-height:1.8;color:#1f2328">
<h2>本地指纹服务（队友服务替身）</h2>
<p>状态：<b style="color:{color}">{h['status']}</b>　模型：<code>{h['model']}</code>　维度：{DIM}</p>
<p>接口：<code>POST /api/fingerprint</code>（multipart，字段 file_a / file_b / text / text_b）</p>
<p style="color:#57606a;font-size:14px">仅供本机开发自测。交付物为后端与合约，本服务不参与提交。</p>
</body>"""


@app.post("/api/fingerprint")
async def fingerprint(file_a: UploadFile = File(None), file_b: UploadFile = File(None),
                      text: str = Form(None), text_b: str = Form(None)):
    t0 = time.time()

    if not _state["loaded"]:
        if _state["error"]:
            return _err(503, f"模型加载失败：{_state['error']}", 503)
        return _err(503, "模型正在加载，请稍后重试", 503)

    # 按队友协议收集输入：文件优先，其次文本
    items = []
    for idx, (up, txt) in enumerate([(file_a, text), (file_b, text_b)], start=1):
        if up is not None:
            raw = await up.read()
            if not raw:
                return _err(4001, f"第 {idx} 个文件为空")
            items.append(("image", raw, up.filename or f"file_{idx}"))
        elif txt is not None and txt.strip():
            items.append(("text", txt.strip(), f"text_{idx}"))

    if not items:
        return _err(4000, "未提供任何输入：请传 file_a / file_b / text / text_b 之一")

    vecs = []
    prints = []
    try:
        for idx, (modality, payload, name) in enumerate(items, start=1):
            vec = _fingerprint_image(payload) if modality == "image" else _fingerprint_text(payload)
            vecs.append(vec)
            prints.append({
                "index": idx,
                "filename": name,
                "dim": int(vec.shape[0]),
                "norm": round(float(np.linalg.norm(vec)), 6),
                "bytes": int(vec.nbytes),
                "modality": modality,
                "vector_hex": _to_hex_le(vec),
            })
    except Exception as e:  # noqa: BLE001
        print("[fingerprint] 计算失败：", traceback.format_exc(), flush=True)
        return _err(5000, f"指纹计算失败：{type(e).__name__}: {e}", 500)

    data = {
        "modality": items[0][0] if len({i[0] for i in items}) == 1 else "mixed",
        "action": "compare" if len(items) >= 2 else "fingerprint",
        "count": len(items),
        "model": MODEL_TAG,
        "model_loaded": True,
        "elapsed_ms": int((time.time() - t0) * 1000),
        "fingerprints": prints,
    }

    # 两个输入时附带比对结果；similarity 与 Java 端余弦算法一致（向量已归一化）
    if len(items) >= 2:
        sim = float(np.dot(vecs[0], vecs[1]))
        data["compare"] = {
            "similarity": round(sim, 6),
            "is_same_source": sim >= THRESHOLD,
            "verdict": "SAME" if sim >= STRONG_THRESHOLD
                       else ("SIMILAR" if sim >= THRESHOLD else "DIFFERENT"),
            "threshold": THRESHOLD,
            "strong_threshold": STRONG_THRESHOLD,
        }

    return {"code": 0, "msg": "ok", "data": data}
