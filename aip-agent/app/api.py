from fastapi import APIRouter
from app.schemas import AgentChatReq, AgentChatResp, AgentReportReq, AgentReportResp
from app.services.llm_service import generate_interview_reply, generate_interview_report
from app.services.asr_service import transcribe_audio
from app.services.tts_service import synthesize_text  # 引入我们刚写的 TTS 服务

router = APIRouter()

@router.post("/chat", response_model=AgentChatResp)
async def agent_chat(req: AgentChatReq):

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
