import os
import base64
import io
import time
import wave
import asyncio
import json

import dashscope
from dashscope.audio.qwen_tts_realtime import QwenTtsRealtime, QwenTtsRealtimeCallback

dashscope.api_key = os.getenv("ALIYUN_API_KEY")

# 模型ID注意:控制台产品名是 Qwen3-TTS-Flash,API实际ID是 qwen3-tts-flash-realtime(实时WS端点)
TTS_MODEL = os.getenv("TTS_MODEL", "qwen3-tts-flash-realtime")
SAMPLE_RATE = 24000  # 该模型输出 PCM_24000HZ_MONO_16BIT
SYNTH_TIMEOUT_SECONDS = 40  # 长回复合成耗时上限


def _pcm_to_wav(pcm: bytes) -> bytes:
    """把裸PCM(24kHz/16bit/单声道)包成标准WAV,前端可直接 data:audio/wav 播放"""
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SAMPLE_RATE)
        w.writeframes(pcm)
    return buf.getvalue()


def _synthesize_blocking(text: str) -> bytes:
    """阻塞版合成:连接实时端点 → 提交文本 → 等收完音频 → 返回WAV字节"""
    state = {"done": False, "pcm": [], "error": None}

    class _CB(QwenTtsRealtimeCallback):
        def on_event(self, m):
            if not isinstance(m, dict):
                return
            t = m.get("type", "")
            if t == "response.audio.delta":
                try:
                    state["pcm"].append(base64.b64decode(m.get("delta", "")))
                except Exception:
                    pass
            elif t == "response.done":
                state["done"] = True
            elif "error" in t:
                state["error"] = json.dumps(m, ensure_ascii=False)[:300]
                state["done"] = True

        def on_close(self, code, msg):
            state["done"] = True

    rt = QwenTtsRealtime(model=TTS_MODEL, callback=_CB())
    try:
        rt.connect()
        rt.append_text(text)
        rt.commit()
        t0 = time.time()
        while not state["done"] and time.time() - t0 < SYNTH_TIMEOUT_SECONDS:
            time.sleep(0.2)
    finally:
        try:
            rt.close()
        except Exception:
            pass

    if state["error"]:
        raise RuntimeError("TTS服务返回错误: " + state["error"])
    pcm = b"".join(state["pcm"])
    if not pcm:
        raise RuntimeError("TTS未返回音频数据")
    return _pcm_to_wav(pcm)


async def synthesize_text(text: str) -> str:
    """
    异步调用 Qwen3-TTS-Flash(实时接口),将文本转为 Base64 WAV
    """
    if not text:
        return ""

    print(f"[TTS] 开始合成语音: {text[:20]}...")

    loop = asyncio.get_event_loop()
    # 实时WS是阻塞调用,放到线程池避免卡死FastAPI事件循环
    wav_bytes = await loop.run_in_executor(None, _synthesize_blocking, text)

    audio_b64 = base64.b64encode(wav_bytes).decode("utf-8")
    print(f"[TTS] 合成成功, WAV {len(wav_bytes)} 字节")
    return audio_b64
