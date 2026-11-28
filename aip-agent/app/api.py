import asyncio
import json
import os

from fastapi import APIRouter, Depends, Header, HTTPException
from fastapi.responses import StreamingResponse
from app.schemas import (
    AgentChatReq,
    AgentChatResp,
    AgentReportReq,
    AgentReportResp,
    IndexDocReq,
    PurgeDocReq,
)
from app.services.llm_service import (
    generate_interview_reply,
    generate_interview_report,
    stream_interview_reply,
)
from app.services.asr_service import transcribe_audio
from app.services.tts_service import synthesize_text  # 引入我们刚写的 TTS 服务
from app.services import rag_service


async def verify_agent_token(x_agent_token: str = Header(default="")):
    """内部调用鉴权:Java端带 X-Agent-Token 头;未配置 AGENT_TOKEN 时放行(兼容旧部署)"""
    expected = os.getenv("AGENT_TOKEN", "")
    if expected and x_agent_token != expected:
        raise HTTPException(status_code=401, detail="invalid agent token")


router = APIRouter(dependencies=[Depends(verify_agent_token)])

async def _prepare_chat(req: AgentChatReq) -> str:
    """
    LLM之前的公共准备(同步/流式共用):ASR语音识别 + RAG知识库检索。
    失败均降级不致命;就地填充 req.currentInput/voiceFeatures/knowledgeBase,返回语音特征。
    """
    # 语音识别 (ASR) —— 失败不致命,降级为文字提示;成功时同时产出语音特征
    voice_features = ""
    if req.audioUrl:
        try:
            asr_result = await transcribe_audio(req.audioUrl)
            recognized_text = asr_result.get("text", "")
            voice_features = asr_result.get("features", "")
            req.currentInput = recognized_text if recognized_text else "（候选人提交了一段语音，但无法听清）"
        except Exception as e:
            print(f"[ASR Error]: {e}")
            req.currentInput = "（语音识别暂不可用，请改用文字输入）"

    if not req.currentInput:
        req.currentInput = "你好"

    # 语音特征喂给本轮LLM(评价表达状态用)
    req.voiceFeatures = voice_features

    # RAG知识库检索(按岗位;失败不致命,降级为无资料)
    knowledge_base = ""
    if req.positionId:
        try:
            loop = asyncio.get_event_loop()
            hits = await loop.run_in_executor(
                None, lambda: rag_service.retrieve(req.positionId, req.currentInput or "")
            )
            if hits:
                knowledge_base = "\n".join(
                    f"{i}. [相似度{score:.2f}] {content}"
                    for i, (score, content) in enumerate(hits, 1)
                )
        except Exception as e:
            print(f"[RAG Error]: {e}")
    req.knowledgeBase = knowledge_base
    return voice_features


def _ndjson(obj) -> str:
    return json.dumps(obj, ensure_ascii=False) + "\n"


async def _chat_stream(req: AgentChatReq):
    """
    NDJSON流式应答,事件顺序:
      delta* → done(元数据) → tts(可选)   或   error
    done先于tts发出,前端拿到done即可解锁输入;TTS合成完再单独推一帧。
    """
    voice_features = await _prepare_chat(req)

    async for ev in stream_interview_reply(req):
        if "delta" in ev:
            yield _ndjson({"type": "delta", "content": ev["delta"]})
        elif "done" in ev:
            done = ev["done"]
            done["voiceFeatures"] = voice_features  # 随对话记录落库(报告复盘用)
            yield _ndjson({"type": "done", **done})
            # 文字转语音 —— 失败不致命,推一帧空音频即可
            tts_b64 = ""
            if done.get("aiReply"):
                try:
                    tts_b64 = await synthesize_text(done["aiReply"])
                except Exception as e:
                    print(f"[TTS Error]: {e}")
                    tts_b64 = ""
            yield _ndjson({"type": "tts", "ttsAudioBase64": tts_b64})
            return
        elif "error" in ev:
            yield _ndjson({"type": "error", "message": ev["error"]})
            return
    # 理论到不了这里(stream_interview_reply至少yield一个事件)
    yield _ndjson({"type": "error", "message": "AI大脑思考异常，请稍后再试"})


@router.post("/chat")
async def agent_chat(req: AgentChatReq):
    # 流式模式:NDJSON边生成边返回;否则走原一次性JSON应答(调试/兼容)
    if req.stream:
        return StreamingResponse(_chat_stream(req), media_type="application/x-ndjson")

    voice_features = await _prepare_chat(req)

    # 大模型思考 (LLM)
    result: AgentChatResp = await generate_interview_reply(req)
    # 把语音特征回传给Java端,随对话记录落库(报告复盘时聚合)
    result.voiceFeatures = voice_features

    # 文字转语音 (TTS) —— 失败不致命,没有配音也返回文字
    if result.aiReply:
        try:
            audio_b64 = await synthesize_text(result.aiReply)
            result.ttsAudioBase64 = audio_b64
        except Exception as e:
            print(f"[TTS Error]: {e}")
            result.ttsAudioBase64 = ""

    return result


@router.post("/report", response_model=AgentReportResp)
async def agent_report(req: AgentReportReq):
    """面试结束后,Java 端调用此接口生成整场面试的评估报告"""
    return await generate_interview_report(req)


@router.post("/index")
async def agent_index(req: IndexDocReq):
    """知识库文档向量化(Java在文档新增/编辑后异步触发);阻塞操作放线程池"""
    loop = asyncio.get_event_loop()
    try:
        result = await loop.run_in_executor(
            None, lambda: rag_service.index_document(req.docId, req.positionId, req.fileUrl)
        )
        return {"ok": True, **result}
    except Exception as e:
        print(f"[RAG Index Error]: doc={req.docId} {e}")
        await loop.run_in_executor(None, rag_service.mark_doc_failed, req.docId)
        return {"ok": False, "error": str(e)}


@router.post("/purge")
async def agent_purge(req: PurgeDocReq):
    """清理某文档的向量分块(Java在文档删除时调用)"""
    loop = asyncio.get_event_loop()
    result = await loop.run_in_executor(None, rag_service.purge_document, req.docId)
    return {"ok": True, **result}
