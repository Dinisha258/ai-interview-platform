import os
import re
import json
import asyncio

import httpx
from openai import AsyncOpenAI
from app.prompts import INTERVIEWER_SYSTEM_PROMPT, REPORT_SYSTEM_PROMPT
from app.schemas import AgentChatReq, AgentChatResp, AgentReportReq, AgentReportResp

# 初始化 DeepSeek 异步客户端
# 默认直连(本机测试直连可达);如需走代理,在 .env 里配置 DEEPSEEK_PROXY=http://127.0.0.1:7890
client = AsyncOpenAI(
    api_key=os.getenv("DEEPSEEK_API_KEY"),
    base_url="https://api.deepseek.com",
    http_client=httpx.AsyncClient(proxy=os.getenv("DEEPSEEK_PROXY") or None)
)

LEVEL_MAP = {1: "实习生", 2: "初级", 3: "中级", 4: "高级"}


def _to_float(value, default=0.0):
    """LLM返回的数值字段可能缺失/为null/是字符串,统一安全转换"""
    try:
        return float(value)
    except (TypeError, ValueError):
        return default


def _to_bool(value, default=False):
    """LLM可能把布尔写成字符串("false"是非空字符串,直接bool会误判为True)"""
    if isinstance(value, str):
        return value.strip().lower() in ("true", "1", "yes")
    return bool(value) if value is not None else default


def build_question_bank(questions) -> str:
    """把题库列表渲染成提示词里的文本块;空题库返回引导语"""
    if not questions:
        return "（该岗位暂无题库，请根据岗位与级别自行设计题目）"
    lines = []
    for i, q in enumerate(questions, 1):
        qtype = q.type or "通用"
        diff = q.difficulty if q.difficulty is not None else "-"
        content = (q.content or "").strip() or "（题目内容为空）"
        answer = (q.answer or "").strip().replace("\n", " ")
        if len(answer) > 300:
            answer = answer[:300] + "..."
        lines.append(f"{i}. 【{qtype}｜难度{diff}】{content}\n   参考答案: {answer or '无'}")
    return "\n".join(lines)


def _build_chat_messages(req: AgentChatReq) -> list:
    """
    组装对话消息(同步/流式共用):
    System保持静态(仅岗位+题库) → 让DeepSeek自动前缀缓存覆盖 system+history,
    每轮只重新prefill易变的当轮用户消息;知识库/语音特征以【系统附注】挂在当轮输入前。
    """
    level_name = LEVEL_MAP.get(req.targetLevel, "未知")
    system_content = INTERVIEWER_SYSTEM_PROMPT.format(
        position_name=req.positionName,
        level_name=level_name,
        question_bank=build_question_bank(req.questions),
    )

    messages = [{"role": "system", "content": system_content}]

    # 灌入历史记忆 (Redis 传过来的,纯候选人对话)
    for msg in req.history:
        # FastAPI 里的 role 规范：ai -> assistant, user -> user
        role = "assistant" if msg.role == "ai" else "user"
        messages.append({"role": role, "content": msg.content})

    # 当轮:系统附注(易变) + 分隔线 + 候选人真实回答
    voice_features = (req.voiceFeatures or "").strip() or "（本轮为文字回答，无语音特征）"
    knowledge_base = (req.knowledgeBase or "").strip() or "（该岗位暂无知识库资料）"
    user_content = (
        f"【系统附注·知识库参考】\n{knowledge_base}\n"
        f"【系统附注·本轮语音特征】\n{voice_features}\n"
        f"---候选人回答---\n{req.currentInput or ''}"
    )
    messages.append({"role": "user", "content": user_content})
    return messages


async def generate_interview_reply(req: AgentChatReq) -> AgentChatResp:
    messages = _build_chat_messages(req)

    try:
        # 召唤 DeepSeek 发起非阻塞请求
        response = await client.chat.completions.create(
            model="deepseek-chat",
            messages=messages,
            response_format={"type": "json_object"}, # 强制要求 DeepSeek 返回 JSON
            temperature=0.7 # 控制面试官的严苛程度，0.7 比较适中
        )

        # 5. 解析并清洗 JSON 结果
        raw_content = response.choices[0].message.content
        result_dict = json.loads(raw_content)

        return AgentChatResp(
            aiReply=result_dict.get("aiReply", "抱歉，我的网络信号不太好，请您继续。"),
            isFinished=result_dict.get("isFinished", False),
            turnScore=_to_float(result_dict.get("turnScore"))
        )

    except Exception as e:
        print(f"[LLM Service Error]: {e}")
        # 兜底返回，防止 Java 端崩溃
        return AgentChatResp(
            aiReply="系统大脑正在升级，请重试一遍你的回答。",
            isFinished=False,
            turnScore=0.0
        )


def _extract_ai_reply(raw: str):
    """
    从DeepSeek JSON模式的增量原文里边解析边提取 aiReply 正文。
    返回 (已生成的正文前缀, 是否已读到闭合引号)。
    每次基于完整raw重扫,保证结果始终是最终正文的前缀,调用方可按长度差增量转发。
    """
    m = re.search(r'"aiReply"\s*:\s*"', raw)
    if not m:
        return "", False
    i = m.end()
    out = []
    while i < len(raw):
        c = raw[i]
        if c == "\\":
            if i + 1 >= len(raw):
                break  # 反斜杠悬在末尾,等下一个增量再解
            n = raw[i + 1]
            if n == "u":
                if i + 6 > len(raw):
                    break  # \uXXXX 未收齐
                try:
                    out.append(chr(int(raw[i + 2:i + 6], 16)))
                except ValueError:
                    pass
                i += 6
                continue
            mapping = {"n": "\n", "t": "\t", "r": "\r", '"': '"', "\\": "\\", "/": "/"}
            out.append(mapping.get(n, n))
            i += 2
            continue
        if c == '"':
            return "".join(out), True
        out.append(c)
        i += 1
    return "".join(out), False


async def stream_interview_reply(req: AgentChatReq):
    """
    流式版面试回复(保持JSON模式输出,提示词零改动):
    先逐段 yield {"delta": 正文增量},最后 yield {"done": {aiReply,isFinished,turnScore}};
    失败 yield {"error": 消息}。绝不抛异常,由调用方转成事件转发给Java端。
    """
    messages = _build_chat_messages(req)
    for attempt in range(2):
        raw = ""
        text = ""
        emitted = 0
        try:
            response = await client.chat.completions.create(
                model="deepseek-chat",
                messages=messages,
                response_format={"type": "json_object"},
                temperature=0.7,
                stream=True,
            )
            async for chunk in response:
                if not chunk.choices:
                    continue
                delta = chunk.choices[0].delta.content or ""
                if not delta:
                    continue
                raw += delta
                text, _ = _extract_ai_reply(raw)
                if len(text) > emitted:
                    yield {"delta": text[emitted:]}
                    emitted = len(text)

            # 流结束:解析完整JSON拿元数据
            result_dict = None
            ai_reply = None
            try:
                result_dict = json.loads(raw)
                ai_reply = result_dict.get("aiReply")
                if not isinstance(ai_reply, str) or not ai_reply:
                    ai_reply = None
            except (json.JSONDecodeError, TypeError, ValueError):
                result_dict = None

            if result_dict is None or ai_reply is None:
                # 还没吐过任何字 → 重试一次(用户看到的是完整回复,无重复)
                if emitted == 0 and attempt == 0:
                    await asyncio.sleep(1)
                    continue
                yield {
                    "done": {
                        "aiReply": text or "抱歉，我的网络信号不太好，请您继续。",
                        "isFinished": False,
                        "turnScore": 0.0,
                    }
                }
                return

            yield {
                "done": {
                    "aiReply": ai_reply,
                    "isFinished": _to_bool(result_dict.get("isFinished")),
                    "turnScore": _to_float(result_dict.get("turnScore")),
                }
            }
            return
        except Exception as e:
            print(f"[LLM Stream Error]: {e}", flush=True)
            if emitted == 0 and attempt == 0:
                await asyncio.sleep(1)
                continue
            yield {"error": "AI大脑思考异常，请稍后再试"}
            return


async def generate_interview_report(req: AgentReportReq) -> AgentReportResp:
    """整场面试结束后,把全部对话记录喂给 DeepSeek 做复盘,生成结构化评估报告"""
    # 1. 组装报告专用 System Prompt(含岗位题库作评分参考+整场语音特征)
    level_name = LEVEL_MAP.get(req.targetLevel, "未知")
    voice_features = (req.voiceFeatures or "").strip() or "（本场面试无语音数据）"
    system_content = REPORT_SYSTEM_PROMPT.format(
        position_name=req.positionName,
        level_name=level_name,
        question_bank=build_question_bank(req.questions),
        voice_features=voice_features
    )

    messages = [{"role": "system", "content": system_content}]

    # 2. 灌入整场面试记录 (Java 端按轮次排序后传过来的)
    for msg in req.dialogues:
        role = "assistant" if msg.role == "ai" else "user"
        messages.append({"role": role, "content": msg.content})

    # 3. 结尾再强调一次任务,确保模型输出报告而不是继续对话
    messages.append({"role": "user", "content": "请基于以上整场面试记录，生成最终评估报告JSON。"})

    # 4. 调用 DeepSeek (报告是结束流程的关键一步,偶发失败/非JSON重试一次;temperature 用低一点,结果更稳定)
    result_dict = None
    last_error = None
    for attempt in range(2):
        try:
            response = await client.chat.completions.create(
                model="deepseek-chat",
                messages=messages,
                response_format={"type": "json_object"},
                temperature=0.4
            )
            result_dict = json.loads(response.choices[0].message.content)
            break
        except Exception as e:
            last_error = e
            print(f"[LLM Report Error] 第{attempt + 1}次尝试失败: {e}")
            if attempt == 0:
                await asyncio.sleep(2)
    if result_dict is None:
        # 抛给Java端:结束接口已改异步,这里失败只影响报告,可稍后"重新生成"
        raise RuntimeError(f"报告生成失败(已重试): {last_error}")

    # 5. radarDimensions 是嵌套 dict,序列化成 JSON 字符串方便 Java 端落库
    radar = result_dict.get("radarDimensions", {})
    radar_str = json.dumps(radar, ensure_ascii=False) if isinstance(radar, dict) else str(radar)

    return AgentReportResp(
        totalScore=_to_float(result_dict.get("totalScore")),
        radarDimensions=radar_str,
        highlights=result_dict.get("highlights", ""),
        weaknesses=result_dict.get("weaknesses", ""),
        learningAdvice=result_dict.get("learningAdvice", "")
    )
