# AI 面试平台（AI Interview Platform）

基于大模型的智能在线面试系统：**AI 面试官实时出题追问、语音对话、逐字流式回复、每轮评分，面试结束自动生成雷达图评估报告**。

![](https://img.shields.io/badge/Spring_Boot-2.5.15-6db33f)
![](https://img.shields.io/badge/Vue-2.6-42b983)
![](https://img.shields.io/badge/FastAPI-0.100+-009688)
![](https://img.shields.io/badge/DeepSeek-Chat-4D6BFE)
![](https://img.shields.io/badge/MySQL-8.0-00758F)
![](https://img.shields.io/badge/Docker-Compose-2496ED)

---

## 功能特性

### 候选人端（面试端）
- 选择岗位与目标等级开始面试；中断后自动恢复进行中的会话
- **文字 / 语音双通道作答**（Enter 发送、Shift+Enter 换行；录音自动转 24kHz WAV 上传并转写）
- AI 面试官**流式回复逐字上屏**，可开关 TTS 配音
- 手动或由 AI 判定自动结束面试，**自动生成评估报告**（综合得分 + 六维雷达图 + 亮点 / 薄弱点 / 学习建议）
- 「我的报告」列表与详情，侧栏展示各场面试得分

### 企业端（管理端）
- 岗位管理、题库管理（分类 / 难度 / 参考答案）
- **知识库管理**：上传 pdf / docx / txt / md → 自动解析、分块、向量化；面试时按岗位检索注入提示词
- 候选人管理、面试会话与完整对话记录查看
- 报告管理，支持**重新生成**（失败时保留原报告）

### AI 能力
| 能力 | 实现 |
|---|---|
| 出题与追问 | DeepSeek 结合岗位题库（优先）+ 企业知识库资料 + 历史对话 |
| 每轮评分 | turnScore（0-100），开场白默认基础分 |
| 整场评估 | 面试结束后生成 6 维雷达图 + 结构化评价 |
| 语音链路 | 阿里云 ASR 语音转写，TTS 配音，语速 / 停顿 / 语气词 / 情绪特征参与评分 |

---

## 系统架构

```mermaid
flowchart TB
    U["用户浏览器"] --> FE["前端 Vue2 + Element UI<br/>面试端 / 企业端 :80"]
    FE -->|"JWT 认证"| BE["后端 Spring Boot<br/>会话编排 / 鉴权 / 报告 :9080"]
    BE -->|"X-Agent-Token · NDJSON 流"| AG["AI Agent FastAPI<br/>ASR / RAG / LLM / TTS :8000"]

    BE --> DB[("MySQL 8<br/>业务数据")]
    BE --> RD[("Redis<br/>JWT + 面试上下文")]
    BE --> MO[("MinIO<br/>录音 / 知识文档")]
    AG --> DB
    AG --> MO

    AG -->|"流式对话 / 报告生成"| DS["DeepSeek 大模型"]
    AG -->|"ASR / TTS / Embedding"| AL["阿里云百炼"]
```

| 服务 | 技术栈 | 端口 | 职责 |
|---|---|---|---|
| 前端 | Vue 2.6 + Element UI + ECharts | 80 | 面试端 + 企业端单页应用 |
| 后端 | Spring Boot 2.5 + MyBatis + JWT（若依框架二次开发） | 9080 | 鉴权、业务 CRUD、面试编排、报告落库 |
| AI Agent | Python FastAPI | 8000 | 编排 ASR → RAG → LLM → TTS |
| 存储 | MySQL 8 / Redis 7 / MinIO | 3306 / 6379 / 9000 | 业务数据 / 登录与面试上下文 / 文件 |
| 外部 AI | DeepSeek API + 阿里云百炼 | - | 大模型对话、语音识别合成、文本向量化 |

---

## 核心链路：流式面试对话

```mermaid
sequenceDiagram
    participant F as 前端
    participant J as 后端
    participant A as Agent
    participant D as DeepSeek
    participant S as Redis / MySQL

    F->>J: POST /api/control/chat（JWT）
    J->>J: 校验会话状态与归属
    J->>A: POST /api/agent/chat（stream=true）
    A->>A: 语音转写 + RAG 知识库检索
    A->>D: chat.completions（stream=true）
    loop 生成过程
        D-->>A: 增量 token
        A-->>J: delta 事件
        J-->>F: 逐字透传上屏
    end
    A-->>J: done 事件（aiReply / turnScore）
    J->>S: Redis 历史闭环 + 对话记录落库
    J-->>F: done（解锁输入，isFinished 则自动结束面试）
    A-->>J: tts 事件（音频）
    J-->>F: 播放配音
```

事件协议（NDJSON，一行一个 JSON）：`delta*` → `done` → `tts`，异常时为 `error`。

---

## 技术亮点

1. **三层 NDJSON 流式输出**
   Agent 保持 DeepSeek JSON 输出模式，从增量流中增量抽取正文（处理转义、`\uXXXX`、半截边界）；后端 `RestTemplate` 逐行读取经 `StreamingResponseBody` 透传；前端 `fetch` + `ReadableStream` 逐字上屏。**首字约 1.8s 出现**，`done` 事件即解锁输入，TTS 单独事件不阻塞文字。

2. **RAG 企业知识库**
   文档自动解析分块 → `text-embedding-v2` 向量化入库；检索时分块向量**按岗位 L2 归一化内存缓存**，NumPy 点积批量算余弦（冷加载 43ms → 热缓存 <1ms），索引 / 删除自动失效；阈值与 TopK 可配置。

3. **Prompt 工程**
   System 提示词保持**岗位级静态**（题库内置），适配 DeepSeek 自动前缀缓存，每轮只重新预填充当轮增量；易变的知识库资料与语音特征以【系统附注】挂在当轮用户消息，历史消息保持纯净。

4. **报告异步生成**
   结束面试接口 **0.05s 返回**，线程池后台调用大模型生成报告，前端 3s 轮询拉取；管理端重新生成失败时保留原报告与分数。

5. **安全体系**
   JWT 认证 + **会话归属校验**（防会话 ID 遍历越权）+ Agent 内部 `X-Agent-Token` 双端配对（防绕过业务层直连烧额度）+ 管理端候选人角色拦截器。

6. **高可用细节**
   Redis 面试上下文过期后从 MySQL 对话记录**重建 AI 记忆**；ASR / RAG / TTS / LLM 单点失败均**降级不阻塞**对话；对话异步落库异常兜底；语音特征（语速、停顿、语气词、音量、情绪）参与打分与报告。

---

## 快速开始

### 方式一：Docker 一键部署（推荐演示）

```bash
git clone <your-repo-url>
cd ai-interview-platform

# 1. 配置 aip-agent/.env
#    DEEPSEEK_API_KEY=sk-xxx        DeepSeek 大模型
#    ALIYUN_API_KEY=sk-xxx          阿里云百炼（ASR/TTS/Embedding）
#    AGENT_TOKEN=xxx                与后端 aip.agent.token 保持一致

# 2. 启动全部服务（自动建库导 SQL、建 MinIO 桶）
docker compose up -d --build
```

访问 **http://localhost**，账号 `admin / admin123`。详见 [DEPLOY.md](DEPLOY.md)。

### 方式二：本地开发

```bash
# 一键启动（资源管理器双击）
start-all.bat        # 自动拉起 Redis / MinIO / 后端 / Agent / 前端，已运行的跳过

# 或手动
java -jar aip-backend/ruoyi-admin/target/ruoyi-admin.jar   # 后端 :9080
cd aip-agent && python main.py                             # Agent :8000（自动热重载）
cd aip-frontend && npm run dev                             # 前端 :80
```

依赖：JDK 1.8、Python 3.10+（`pip install -r requirements.txt`）、Node 14+、MySQL 8（库 `aip`）、Redis、MinIO。

### 关键配置

| 配置 | 位置 | 说明 |
|---|---|---|
| `DEEPSEEK_API_KEY` / `ALIYUN_API_KEY` | `aip-agent/.env` | 大模型与阿里云凭据 |
| `AGENT_TOKEN` ↔ `aip.agent.token` | `.env` ↔ `application.yml` | **两处必须一致**，Agent 据此拒绝外部直连 |
| `AIP_DB_PWD` | 环境变量 | 数据库密码，默认 `123456` |
| `RAG_TOP_K` / `RAG_THRESHOLD` | `.env` | 知识库检索条数与相似度阈值 |

---

## 项目结构

```
ai-interview-platform/
├── aip-frontend/                      # Vue2 前端（面试端 + 企业端）
│   └── src/
│       ├── views/aip/InterviewChat/   # 流式聊天主界面
│       ├── views/aip/                 # 岗位/题库/知识库/候选人/报告管理
│       └── components/ReportDetail/   # 评估报告弹窗（雷达图）
├── aip-backend/                       # Spring Boot 后端（若依二次开发）
│   └── ruoyi-system/src/main/java/com/ruoyi/aip/
│       ├── controller/control/        # 面试流程（start/chat/end/报告）
│       ├── controller/manage/         # 企业端 CRUD + 知识库向量化触发
│       ├── service/impl/              # 会话编排、流式透传、报告生成
│       └── config/                    # 管理端角色拦截器等
├── aip-agent/                         # FastAPI AI 智能体
│   └── app/services/
│       ├── llm_service.py             # DeepSeek 流式调用 + 正文增量抽取
│       ├── rag_service.py             # 分块向量化、缓存检索
│       ├── asr_service.py             # 语音转写 + 语音特征分析
│       └── tts_service.py             # 语音合成
├── docker-compose.yml                 # 一键部署（含 SQL 初始化）
└── DEPLOY.md                          # Docker 部署说明
```

---

## 界面预览

**在线面试**（流式对话 · 结束横幅 · 侧栏得分徽标）

![在线面试](docs/screenshot-chat.png)

**评估报告**（六维雷达图 · 亮点/薄弱点/学习建议）

![评估报告](docs/screenshot-report.png)

**面试配置 → 知识库文档**（文档向量化状态）

![知识库](docs/screenshot-doc.png)

**面试会话**（岗位/级别标签 · 得分着色 · 对话记录弹窗）

![会话记录](docs/screenshot-session.png)

---

## 项目分工与演进

本项目由三人协作起步，2026 年 4 月起由本人主导后续迭代。

| 阶段 | 时间 | 主要工作 |
|---|---|---|
| 项目起步 | 2026.03 - 2026.04 | 团队协作：基于 [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) 完成框架接入与首版业务骨架（domain / service / mapper / controller、前端页面骨架、Agent 服务初版） |
| 主导迭代 | 2026.04 - 至今 | 由本人负责后端与 AI 链路：三层 NDJSON 流式对话、RAG 知识库与向量缓存、ASR/TTS 语音链路、会话归属校验、报告异步生成、Docker 部署与文档 |

> 说明：仓库提交历史中，2026.04.08 之前的提交来自团队协作阶段；此后至 2026.12.14 的功能迭代、性能优化与部署改造均由本人完成。

---

## 致谢

- 后端基于 [RuoYi-Vue](https://gitee.com/y_project/RuoYi-Vue) 开源框架二次开发
- 大模型能力由 DeepSeek 与阿里云百炼提供
