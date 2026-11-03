import os
import io
import json
import time
import wave
import base64
import asyncio
import array
import math
import re
from collections import Counter

import httpx
import dashscope
from dashscope.audio.qwen_omni import (
    OmniRealtimeConversation,
    OmniRealtimeCallback,
    AudioFormat,
    MultiModality,
)
from dashscope.audio.qwen_omni.omni_realtime import TranscriptionParams

dashscope.api_key = os.getenv("ALIYUN_API_KEY")

# 模型ID注意:控制台产品名是 Qwen-Audio-ASR-Flash-Streaming,API实际ID是 qwen3-asr-flash-realtime
ASR_MODEL = os.getenv("ASR_MODEL", "qwen3-asr-flash-realtime")
ASR_SAMPLE_RATE = 24000  # 与前端录音转WAV的目标采样率一致
TRANSCRIBE_TIMEOUT_SECONDS = 60

# 常见语气词/口头禅(统计频率,反映表达流畅度)
FILLER_PATTERN = re.compile(r"(呃|嗯|啊|哦|那个|就是说|就是|这个|然后|对吧|是吧|嘛|啦)")


def _transcribe_pcm_blocking(pcm: bytes, sample_rate: int) -> dict:
    """阻塞版转写:实时端点送裸PCM → 等completed事件 → 返回文本+逐段情绪标签"""
    state = {"text": "", "emotions": [], "done": False, "error": None}

    class _CB(OmniRealtimeCallback):
        def on_event(self, m):
            if not isinstance(m, dict):
                return
            t = m.get("type", "")
            if t == "conversation.item.input_audio_transcription.completed":
                state["text"] = m.get("transcript") or m.get("text") or state["text"]
                state["done"] = True
            elif t == "conversation.item.input_audio_transcription.text":
                # 增量结果:做兜底 + 收集每段的情绪标签
                if m.get("stash"):
                    state["text"] = m["stash"]
                elif m.get("text") and not state["text"]:
                    state["text"] = m["text"]
                emotion = m.get("emotion")
                if emotion:
                    state["emotions"].append(emotion)
            elif "error" in t:
                state["error"] = json.dumps(m, ensure_ascii=False)[:300]
                state["done"] = True

    conv = OmniRealtimeConversation(model=ASR_MODEL, callback=_CB())
    try:
        conv.connect()
        conv.update_session(
            output_modalities=[MultiModality.TEXT],
            input_audio_format=AudioFormat.PCM_24000HZ_MONO_16BIT,
            enable_turn_detection=False,
            transcription_params=TranscriptionParams(
                language="zh", sample_rate=sample_rate, input_audio_format="pcm"
            ),
        )
        step = int(sample_rate * 0.1) * 2  # 16bit=2字节/采样,每片0.1秒
        for i in range(0, len(pcm), step):
            conv.append_audio(base64.b64encode(pcm[i : i + step]).decode())
        conv.commit()
        time.sleep(0.5)
        try:
            conv.create_response()
        except Exception:
            pass

        t0 = time.time()
        while not state["done"] and time.time() - t0 < TRANSCRIBE_TIMEOUT_SECONDS:
            time.sleep(0.2)
    finally:
        try:
            conv.close()
        except Exception:
            pass

    if state["error"]:
        raise RuntimeError("ASR服务返回错误: " + state["error"])
    return {"text": (state["text"] or "").strip(), "emotions": state["emotions"]}


def _analyze_voice(pcm: bytes, sample_rate: int, text: str, emotions: list) -> str:
    """
    从裸PCM+文本+情绪标签计算语音特征摘要(给LLM打分用的"表达状态"依据):
    语速 / 停顿占比与次数 / 语气词频率 / 音量平稳度 / 情绪分布
    """
    if not pcm or sample_rate <= 0:
        return ""

    samples = array.array("h", pcm)
    duration = len(samples) / sample_rate
    if duration < 0.5:
        return ""

    # --- 按100ms分帧算能量,识别静音(停顿) ---
    frame_size = max(1, int(sample_rate * 0.1))
    energies = []
    for i in range(0, len(samples), frame_size):
        seg = samples[i : i + frame_size]
        if len(seg) < frame_size // 2:
            break
        energies.append(math.sqrt(sum(s * s for s in seg) / len(seg)))

    if not energies:
        return ""

    max_e = max(energies)
    threshold = max(150.0, max_e * 0.08)  # 相对阈值,抗录音音量差异
    silent = [e < threshold for e in energies]

    # 停顿:连续>=3帧静音(约0.3秒)算一次停顿
    pause_count = 0
    pause_frames = 0
    run = 0
    for s in silent:
        if s:
            run += 1
        else:
            if run >= 3:
                pause_count += 1
                pause_frames += run
            run = 0
    if run >= 3:
        pause_count += 1
        pause_frames += run

    total_frames = len(energies)
    pause_ratio = pause_frames / total_frames
    speech_duration = max(0.1, duration - pause_frames * 0.1)

    # --- 语速(字/秒,去掉标点) ---
    chars = len(re.sub(r"[^一-龥A-Za-z0-9]", "", text))
    speed = chars / speech_duration if chars else 0

    # --- 语气词 ---
    fillers = FILLER_PATTERN.findall(text)
    filler_count = len(fillers)

    # --- 音量平稳度(有声帧能量的变异系数) ---
    speech_energies = [e for e, s in zip(energies, silent) if not s]
    if len(speech_energies) >= 2:
        mean_e = sum(speech_energies) / len(speech_energies)
        var = sum((e - mean_e) ** 2 for e in speech_energies) / len(speech_energies)
        cv = math.sqrt(var) / mean_e if mean_e > 0 else 1.0
        if cv < 0.3:
            stability = "平稳"
        elif cv < 0.5:
            stability = "较平稳"
        else:
            stability = "波动较大"
    else:
        stability = "数据不足"

    # --- 语速评级 ---
    if speed < 2.5:
        speed_level = "偏慢"
    elif speed <= 5.0:
        speed_level = "中等"
    else:
        speed_level = "偏快"

    # --- 情绪分布(ASR自带标签) ---
    emotion_part = ""
    if emotions:
        counter = Counter(emotions)
        total_e = sum(counter.values())
        top = counter.most_common(3)
        emotion_part = "，情绪以" + "、".join(
            f"{k}{round(v / total_e * 100)}%" for k, v in top
        ) + "为主"

    summary = (
        f"语速{speed_level}({speed:.1f}字/秒)，"
        f"停顿占比{round(pause_ratio * 100)}%(明显停顿{pause_count}次)，"
        f"语气词{filler_count}次，"
        f"音量{stability}"
        f"{emotion_part}"
    )
    return summary


async def transcribe_audio(audio_url: str) -> dict:
    """
    异步转写:从MinIO下载录音(WAV) → 提取裸PCM → 实时端点转文字
    返回 {"text": 转写文本, "features": 语音特征摘要}
    """
    if not audio_url:
        return {"text": "", "features": ""}

    print(f"[ASR] 开始处理音频: {audio_url}")

    # 1. 异步下载 MinIO 里的音频文件
    async with httpx.AsyncClient() as client:
        response = await client.get(audio_url, timeout=30)
        if response.status_code != 200:
            raise Exception(f"无法从 MinIO 下载音频，状态码: {response.status_code}")
        audio_bytes = response.content

    # 2. 解析WAV头,拿到裸PCM(前端已转成24kHz/16bit/单声道WAV)
    try:
        with wave.open(io.BytesIO(audio_bytes), "rb") as w:
            channels = w.getnchannels()
            sampwidth = w.getsampwidth()
            rate = w.getframerate()
            frames = w.readframes(w.getnframes())
    except Exception:
        raise Exception("音频不是合法WAV格式(前端需转成WAV后再上传)")

    if sampwidth != 2:
        raise Exception(f"仅支持16bit音频,当前{sampwidth * 8}bit")

    # 多声道混成单声道
    if channels > 1:
        samples = array.array("h", frames)
        mono = array.array("h")
        for i in range(0, len(samples), channels):
            mono.append(sum(samples[i : i + channels]) // channels)
        frames = mono.tobytes()

    # 3. 线程池里跑阻塞的实时转写(返回文本+情绪标签)
    loop = asyncio.get_event_loop()
    result = await loop.run_in_executor(None, _transcribe_pcm_blocking, frames, rate)

    text = result["text"]
    features = _analyze_voice(frames, rate, text, result.get("emotions") or [])

    print(f"[ASR] 识别成功: {text[:60]}")
    if features:
        print(f"[ASR] 语音特征: {features}")
    return {"text": text, "features": features}
