"""
RAG 知识库服务:
- 索引:下载文档(pdf/docx/txt/md) → 解析 → 分块 → text-embedding-v2 向量化 → 存 aip_doc_chunk
- 检索:问题向量化 → 与该岗位的分块做余弦相似度 → TopK(≥阈值) 供LLM出题参考
- 性能:分块向量按岗位缓存在内存(L2归一化后余弦=点积,NumPy批量算),
  索引/删除文档时整体失效;不再每轮全量加载JSON解析
- 本模块均为阻塞操作,调用方(FastAPI)请放入线程池执行
"""
import os
import io
import json
import re
import threading
from datetime import datetime

import numpy as np
import requests
import pymysql
import httpx

EMBED_MODEL = os.getenv("RAG_EMBED_MODEL", "text-embedding-v2")
EMBED_URL = "https://dashscope.aliyuncs.com/api/v1/services/embeddings/text-embedding/text-embedding"
RAG_TOP_K = int(os.getenv("RAG_TOP_K", "3"))
RAG_THRESHOLD = float(os.getenv("RAG_THRESHOLD", "0.40"))
RAG_MAX_CHUNKS = int(os.getenv("RAG_MAX_CHUNKS", "800"))  # 单岗位最多载入的分块数(防止全表扫描过重)
CHUNK_SIZE = 500      # 目标分块长度(字)
CHUNK_OVERLAP = 60    # 硬切时的重叠字数


def _db():
    return pymysql.connect(
        host=os.getenv("MYSQL_HOST", "127.0.0.1"),
        port=int(os.getenv("MYSQL_PORT", "3306")),
        user=os.getenv("MYSQL_USER", "root"),
        password=os.getenv("MYSQL_PWD", ""),
        database=os.getenv("MYSQL_DB", "aip"),
        charset="utf8mb4",
    )


def embed_texts(texts):
    """批量文本→向量(text-embedding-v2/1536维,每批10条;该型号实测有免费额度)"""
    key = os.getenv("ALIYUN_API_KEY")
    out = []
    for i in range(0, len(texts), 10):
        batch = texts[i:i + 10]
        resp = requests.post(
            EMBED_URL,
            json={"model": EMBED_MODEL, "input": {"texts": batch}},
            headers={"Authorization": "Bearer " + key, "Content-Type": "application/json"},
            timeout=30,
        )
        if resp.status_code != 200:
            raise RuntimeError(f"embedding失败 HTTP{resp.status_code}: {resp.text[:150]}")
        data = (resp.json().get("output") or {}).get("embeddings") or []
        data = sorted(data, key=lambda x: x.get("index", 0))
        out.extend([e["embedding"] for e in data])
    if len(out) != len(texts):
        raise RuntimeError(f"embedding数量不符: {len(out)}/{len(texts)}")
    return out


# ---- 分块向量内存缓存: position_id -> (L2归一化矩阵[N,D], 内容列表) ----
_cache_lock = threading.Lock()
_chunk_cache = {}


def _invalidate_cache():
    """索引/删除文档后调用,下次检索时整体重建(岗位数量少,重建成本低)"""
    with _cache_lock:
        _chunk_cache.clear()


def _load_position_chunks(position_id):
    """加载某岗位全部分块向量并L2归一化(带缓存);返回 (matrix, contents)"""
    with _cache_lock:
        if position_id in _chunk_cache:
            return _chunk_cache[position_id]
    conn = _db()
    try:
        with conn.cursor() as cur:
            cur.execute(
                "select content, embedding from aip_doc_chunk where position_id = %s limit %s",
                (position_id, RAG_MAX_CHUNKS),
            )
            rows = cur.fetchall()
    finally:
        conn.close()
    contents, vectors = [], []
    for content, emb_json in rows:
        try:
            vectors.append(json.loads(emb_json))
            contents.append(content)
        except Exception:
            continue
    if vectors:
        matrix = np.asarray(vectors, dtype=np.float32)
        norms = np.linalg.norm(matrix, axis=1, keepdims=True)
        norms[norms == 0] = 1.0
        matrix = matrix / norms
    else:
        matrix = np.zeros((0, 0), dtype=np.float32)
    with _cache_lock:
        _chunk_cache[position_id] = (matrix, contents)
    return matrix, contents


def _extract_text(content: bytes, filename: str) -> str:
    """按文件类型提取纯文本(支持 PDF/DOCX/TXT/MD)"""
    low = (filename or "").lower()
    if low.endswith(".pdf") or content[:4] == b"%PDF":
        from pypdf import PdfReader
        reader = PdfReader(io.BytesIO(content))
        return "\n".join((page.extract_text() or "") for page in reader.pages)
    if low.endswith(".docx"):
        from docx import Document
        doc = Document(io.BytesIO(content))
        parts = [p.text for p in doc.paragraphs if p.text.strip()]
        for table in doc.tables:
            for row in table.rows:
                parts.append(" | ".join(cell.text for cell in row.cells))
        return "\n".join(parts)
    # 文本类:依次尝试常见编码
    for enc in ("utf-8", "gbk", "utf-16"):
        try:
            return content.decode(enc)
        except Exception:
            continue
    raise RuntimeError("无法识别的文件类型(支持 pdf/docx/txt/md)")


def _chunk_text(text: str):
    """按段落聚合成约500字的分块,超长段硬切(带重叠),丢弃过短噪音块"""
    text = re.sub(r"\r\n?", "\n", text or "")
    text = re.sub(r"\n{3,}", "\n\n", text).strip()
    if not text:
        return []
    paragraphs = [p.strip() for p in re.split(r"\n\s*\n", text) if p.strip()]
    chunks, buf = [], ""
    for para in paragraphs:
        if len(buf) + len(para) + 1 <= CHUNK_SIZE:
            buf = (buf + "\n" + para) if buf else para
            continue
        if buf:
            chunks.append(buf)
            buf = ""
        while len(para) > CHUNK_SIZE:
            chunks.append(para[:CHUNK_SIZE])
            para = para[CHUNK_SIZE - CHUNK_OVERLAP:]
        buf = para
    if buf:
        chunks.append(buf)
    return [c for c in chunks if len(c) >= 10]


def index_document(doc_id, position_id, file_url):
    """下载→解析→分块→向量化→写入 aip_doc_chunk,并回写文档表状态"""
    print(f"[RAG] 开始索引 doc={doc_id}: {file_url[:100]}")
    resp = httpx.get(file_url, timeout=60)
    if resp.status_code != 200:
        raise RuntimeError(f"下载文档失败 HTTP{resp.status_code}")
    filename = file_url.split("?")[0].split("/")[-1]
    text = _extract_text(resp.content, filename)
    chunks = _chunk_text(text)
    if not chunks:
        raise RuntimeError("文档内容为空或无法提取文本")
    embeddings = embed_texts(chunks)

    conn = _db()
    try:
        with conn.cursor() as cur:
            cur.execute("delete from aip_doc_chunk where doc_id = %s", (doc_id,))  # 重索引先清旧块
            now = datetime.now()
            for idx, (content, emb) in enumerate(zip(chunks, embeddings)):
                cur.execute(
                    "insert into aip_doc_chunk(doc_id, position_id, chunk_index, content, embedding, create_time)"
                    " values(%s, %s, %s, %s, %s, %s)",
                    (doc_id, position_id, idx, content, json.dumps(emb, ensure_ascii=False), now),
                )
            cur.execute(
                "update aip_knowledge_doc set vector_status = 1, last_vector_time = %s where id = %s",
                (now, doc_id),
            )
        conn.commit()
    finally:
        conn.close()
    _invalidate_cache()
    print(f"[RAG] 索引完成 doc={doc_id}, 共{len(chunks)}块")
    return {"chunks": len(chunks)}


def mark_doc_failed(doc_id):
    """索引失败时标记文档状态=2(失败),保证页面可见"""
    try:
        conn = _db()
        try:
            with conn.cursor() as cur:
                cur.execute("update aip_knowledge_doc set vector_status = 2 where id = %s", (doc_id,))
            conn.commit()
        finally:
            conn.close()
    except Exception as e:
        print(f"[RAG] 标记失败状态出错: {e}")


def purge_document(doc_id):
    """删除某文档的全部分块(文档被删除/重新索引前调用)"""
    conn = _db()
    try:
        with conn.cursor() as cur:
            cur.execute("delete from aip_doc_chunk where doc_id = %s", (doc_id,))
        conn.commit()
    finally:
        conn.close()
    _invalidate_cache()
    return {"ok": True}


def retrieve(position_id, query, top_k=None):
    """按岗位过滤 + 余弦相似度 TopK(低于阈值不返回);返回 [(相似度, 文本), ...]
    分块矩阵走内存缓存,查询向量现算;L2归一化后余弦=点积,NumPy批量完成"""
    top_k = top_k or RAG_TOP_K
    if not position_id or not (query or "").strip():
        return []
    qv = np.asarray(embed_texts([query.strip()])[0], dtype=np.float32)
    qn = float(np.linalg.norm(qv))
    if qn > 0:
        qv = qv / qn
    matrix, contents = _load_position_chunks(position_id)
    if matrix.shape[0] == 0:
        return []
    scores = matrix @ qv  # (N,) 归一化点积=余弦
    order = np.argsort(-scores)
    result = []
    for i in order:
        score = float(scores[i])
        if score < RAG_THRESHOLD:
            break  # 已按分数降序,后面只会更低
        result.append((score, contents[int(i)]))
        if len(result) >= top_k:
            break
    return result
