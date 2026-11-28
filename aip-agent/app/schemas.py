from pydantic import BaseModel
from typing import List, Optional

class ChatMessage(BaseModel):
    role: str
    content: str

class QuestionItem(BaseModel):
    """岗位题库条目(后端从 aip_question 表查出后传过来)"""
    type: Optional[str] = None       # 题目分类
    difficulty: Optional[int] = None # 难度系数1-4
    content: Optional[str] = None    # 题目内容
    answer: Optional[str] = None     # 标准参考答案

class AgentChatReq(BaseModel):
    sessionId: int
    currentInput: Optional[str] = None # 可选，语音模式下这个字段可能是空的
    audioUrl: Optional[str] = None     # 接收 MinIO 的录音下载链接
    positionName: str
    targetLevel: int
    positionId: Optional[int] = None   # 岗位ID(RAG按岗位检索知识库用)
    history: List[ChatMessage] = []
    questions: List[QuestionItem] = [] # 该岗位题库(出题与打分参考)
    voiceFeatures: Optional[str] = None # 本轮语音特征(由Agent算出后填入,文字回答为空)
    knowledgeBase: Optional[str] = None # 检索到的知识库资料(Agent内部填充,Java不传)
    stream: bool = False                # true=NDJSON流式返回(delta/done/tts/error事件)


class IndexDocReq(BaseModel):
    """文档向量化请求(知识库新增/编辑后由Java异步触发)"""
    docId: int
    positionId: Optional[int] = None
    fileUrl: str


class PurgeDocReq(BaseModel):
    """清理文档分块(知识库删除文档时调用)"""
    docId: int

class AgentChatResp(BaseModel):
    aiReply: str
    isFinished: bool
    turnScore: float
    ttsAudioBase64: str = ""  # 直接返给前端播放的音频流
    voiceFeatures: str = ""   # 本轮语音特征摘要(Java端落库,供报告复盘)

class AgentReportReq(BaseModel):
    """报告生成请求:整场面试结束后,Java端把全部对话记录打包发过来"""
    sessionId: int
    positionName: str
    targetLevel: int
    dialogues: List[ChatMessage] = []  # 整场对话 [{role, content}, ...]
    questions: List[QuestionItem] = [] # 岗位题库(报告打分参考)
    voiceFeatures: str = ""            # 整场语音特征聚合(各轮摘要拼接,可能为空)

class AgentReportResp(BaseModel):
    """报告生成结果:Java端落库到 aip_interview_report 表"""
    totalScore: float = 0.0
    radarDimensions: str = ""      # JSON字符串: {"专业知识":85, "逻辑表达":80, ...}
    highlights: str = ""
    weaknesses: str = ""
    learningAdvice: str = ""
