<template>
  <div class="chat-container">
    <div class="sidebar">
      <div class="sidebar-header">
        <span class="title">面试记录</span>
        <el-button type="primary" size="mini" icon="el-icon-plus" @click="openNewDialog">新面试</el-button>
      </div>
      <div class="session-list">
        <div
          v-for="session in sessionList"
          :key="session.id"
          :class="['session-item', { active: activeSessionId === session.id }]"
          @click="handleSelectSession(session.id)"
        >
          <div class="session-title">{{ session.positionName || '未知岗位' }} 面试</div>
          <div class="session-time">{{ session.createTime }}
            <el-tag v-if="session.status === 0" size="mini" type="success">进行中</el-tag>
            <el-tag v-else size="mini" type="info">已结束</el-tag>
            <span
              v-if="session.status === 1 && session.totalScore != null"
              :class="['score-badge', scoreLevelClass(session.totalScore)]"
            >{{ Number(session.totalScore).toFixed(0) }}分</span>
          </div>
        </div>
      </div>
    </div>

    <div class="main-chat">
      <div class="chat-header">
        <div class="chat-title">
          <i class="el-icon-headset"></i>
          <span>{{ sessionTitle }}</span>
          <el-tag v-if="activeSession" size="mini" type="info">{{ levelText }}</el-tag>
          <el-tag v-if="isSessionActive && roundNum > 0" size="mini" type="warning">第 {{ roundNum }} 轮</el-tag>
          <el-tag v-if="activeSession && !isSessionActive" size="mini" type="info">已结束</el-tag>
        </div>
        <div class="chat-header-actions">
          <el-button
            size="mini"
            plain
            :type="muted ? 'info' : 'primary'"
            @click="toggleMute"
          >{{ muted ? '配音关' : '配音开' }}</el-button>
          <el-button type="danger" size="small" plain icon="el-icon-switch-button" @click="handleEndInterview" :disabled="!isSessionActive" :loading="endLoading">
            {{ endLoading ? '报告生成中...' : '结束面试' }}
          </el-button>
        </div>
      </div>

      <div class="chat-body">
        <div class="chat-box" ref="chatBox" @scroll="handleChatScroll">
          <!-- 空状态:没有任何面试记录时,由用户主动点击开始(不自动弹窗) -->
          <div v-if="messageList.length === 0" class="chat-empty">
            <i class="el-icon-headset chat-empty-icon"></i>
            <p class="chat-empty-text">选择左侧历史面试回顾，或开始一场新的面试</p>
            <el-button type="primary" icon="el-icon-plus" @click="openNewDialog">开始新面试</el-button>
          </div>
          <div v-for="(msg, index) in messageList" :key="index" :class="['message-row', msg.role === 'user' ? 'is-user' : 'is-ai']">

            <div class="avatar ai-avatar" v-if="msg.role === 'ai'">AI</div>

            <div class="message-bubble">
              <div class="text-content" v-if="!msg.isThinking" v-html="formatText(msg.content)"></div>

              <div class="thinking-dots" v-else>
                <span></span><span></span><span></span>
              </div>
            </div>

            <div class="avatar user-avatar" v-if="msg.role === 'user'">我</div>
          </div>
        </div>
        <!-- 向上翻阅历史时,提供回到底部的入口(流式输出不再强行拽回) -->
        <button v-show="!atBottom" class="jump-latest" @click="jumpToLatest">
          <i class="el-icon-bottom"></i> 最新
        </button>
      </div>

      <!-- 会话结束后的状态横幅:明确告知结果与下一步 -->
      <div v-if="activeSession && !isSessionActive" class="ended-banner">
        <span class="ended-text">
          <i class="el-icon-info"></i>
          本场面试已结束{{ reportData ? '，评估报告已生成' : '，可点击查看评估报告' }}
        </span>
        <span class="ended-actions">
          <el-button size="mini" type="primary" plain icon="el-icon-document" @click="viewReport">查看报告</el-button>
          <el-button size="mini" type="success" plain icon="el-icon-plus" @click="openNewDialog">开始新面试</el-button>
        </span>
      </div>

      <div class="chat-input-area">
        <el-input
          type="textarea"
          :rows="3"
          :placeholder="inputPlaceholder"
          v-model="inputContent"
          resize="none"
          :disabled="!isSessionActive || isRecording"
          @keydown.enter.native="handleInputKeyup"
        ></el-input>
        <div class="input-actions">
          <div class="input-actions-left">
            <el-tooltip :content="isRecording ? '点击停止录音并发送' : '点击开始语音输入'" placement="top">
              <el-button
                :type="isRecording ? 'danger' : 'info'"
                circle
                :icon="isRecording ? 'el-icon-turn-off-microphone' : 'el-icon-mic'"
                @click="handleVoiceInput"
                :disabled="isAiReplying || !isSessionActive"
              ></el-button>
            </el-tooltip>
            <span v-if="isRecording" class="recording-hint">录音中... {{ recordingSeconds }}s</span>
            <span v-else-if="isSessionActive" class="input-hint">Enter 发送 · Shift+Enter 换行</span>
          </div>
          <el-button type="primary" :loading="isAiReplying" @click="handleSend" :disabled="!isSessionActive">发送回答 <i class="el-icon-s-promotion"></i></el-button>
        </div>
      </div>
    </div>

    <!-- 新建面试对话框 -->
    <el-dialog title="开始新面试" :visible.sync="showNewDialog" width="420px" :close-on-click-modal="false">
      <el-form :model="newForm" label-width="80px">
        <el-form-item label="面试岗位">
          <el-select v-model="newForm.positionId" placeholder="请选择岗位" style="width: 100%">
            <el-option v-for="p in positionOptions" :key="p.id" :label="p.name" :value="p.id"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="目标等级">
          <el-select v-model="newForm.targetLevel" placeholder="请选择等级" style="width: 100%">
            <el-option :value="1" label="实习生"></el-option>
            <el-option :value="2" label="初级"></el-option>
            <el-option :value="3" label="中级"></el-option>
            <el-option :value="4" label="高级"></el-option>
          </el-select>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="showNewDialog = false">取消</el-button>
        <el-button type="primary" :loading="newLoading" @click="handleStartInterview">开始面试</el-button>
      </div>
    </el-dialog>

    <!-- 面试报告弹窗(结束后自动弹出) -->
    <ReportDetail :visible.sync="showReportDialog" :report="reportData" />
  </div>
</template>

<script>
import { startInterview, endInterview, listMySessions, getDialogues, uploadAudio, listPositionOptions } from "@/api/aip/interview";
import { listMyReports } from "@/api/aip/report";
import { getToken } from "@/utils/auth";
import ReportDetail from "@/components/ReportDetail/index.vue";

export default {
  name: "InterviewChat",
  components: { ReportDetail },
  data() {
    return {
      activeSessionId: null,
      isAiReplying: false,
      inputContent: "",
      roundNum: 0,
      sessionList: [],
      messageList: [],
      // 结束面试/报告生成
      endLoading: false,
      showReportDialog: false,
      reportData: null,
      // 新建面试
      showNewDialog: false,
      newLoading: false,
      newForm: { positionId: null, targetLevel: null },
      positionOptions: [],
      // 语音录制
      isRecording: false,
      recordingSeconds: 0,
      mediaRecorder: null,
      audioChunks: [],
      recordingTimer: null,
      // TTS配音开关(持久化) + 滚动位置跟踪(上翻阅读时不强制拽回底部)
      muted: localStorage.getItem('aip_tts_muted') === '1',
      atBottom: true
    };
  },
  computed: {
    activeSession() {
      return this.sessionList.find(s => s.id === this.activeSessionId);
    },
    isSessionActive() {
      return this.activeSession && this.activeSession.status === 0;
    },
    // 头部:当前面试岗位名
    sessionTitle() {
      if (!this.activeSession) return 'AI 面试官';
      return (this.activeSession.positionName || '未知岗位') + ' 面试';
    },
    levelText() {
      const map = { 1: '实习生', 2: '初级', 3: '中级', 4: '高级' };
      return map[this.activeSession && this.activeSession.targetLevel] || '';
    },
    inputPlaceholder() {
      if (!this.isSessionActive) return '本场面试已结束，可查看报告或开始新面试';
      if (this.isRecording) return '录音中，点击麦克风按钮停止并发送…';
      return '请输入你的回答，Enter 发送，Shift+Enter 换行…';
    }
  },
  created() {
    this.loadSessions();
  },
  beforeDestroy() {
    this.stopRecording();
  },
  methods: {
    // 加载当前用户的会话列表(不自动弹新建面试弹窗:优先进行中,其次最近一场;全新用户展示空状态)
    async loadSessions() {
      try {
        const res = await listMySessions();
        let list = res.data || [];
        // 排序:进行中置顶,其余按创建时间倒序(同秒按ID倒序)
        list = list.slice().sort((a, b) => {
          if (a.status === 0 && b.status !== 0) return -1;
          if (b.status === 0 && a.status !== 0) return 1;
          const ta = (a.createTime || '').toString();
          const tb = (b.createTime || '').toString();
          if (ta !== tb) return tb.localeCompare(ta);
          return (b.id || 0) - (a.id || 0);
        });
        this.sessionList = list;
        const target = list.find(s => s.status === 0) || list[0];
        if (target) {
          this.activeSessionId = target.id;
          this.loadDialogues(target.id);
        } else {
          // 没有任何面试记录:清空现场,展示空状态(由用户点击"开始新面试")
          this.activeSessionId = null;
          this.messageList = [];
          this.roundNum = 0;
        }
      } catch (e) {
        console.error("加载会话列表失败", e);
      }
    },

    // 打开新建面试对话框
    async openNewDialog() {
      this.newForm = { positionId: null, targetLevel: null };
      this.showNewDialog = true;
      try {
        const res = await listPositionOptions();
        this.positionOptions = res.data || res.rows || [];
      } catch (e) {
        this.$message.error("加载岗位列表失败");
      }
    },

    // 开始新面试
    async handleStartInterview() {
      if (!this.newForm.positionId) {
        this.$message.warning("请选择面试岗位");
        return;
      }
      if (!this.newForm.targetLevel) {
        this.$message.warning("请选择目标等级");
        return;
      }
      this.newLoading = true;
      try {
        await startInterview(this.newForm);
        this.showNewDialog = false;
        this.$message.success("面试已开始");
        // 重新加载:loadSessions 会自动选中刚创建的进行中会话并加载对话
        await this.loadSessions();
      } catch (e) {
        this.$message.error("创建面试失败，请重试");
        console.error("创建面试失败", e);
      } finally {
        this.newLoading = false;
      }
    },

    // 加载指定会话的对话记录
    async loadDialogues(sessionId) {
      try {
        const res = await getDialogues(sessionId);
        const dialogues = res.data || [];
        this.messageList = [];
        this.roundNum = 0;
        // 静态开场白
        this.messageList.push({
          role: 'ai',
          content: "你好，我是AI面试官。我已经准备好对你进行技术面了，请先做一个简单的自我介绍吧。",
          isThinking: false
        });
        // 还原历史对话
        dialogues.forEach(d => {
          if (d.userContent) {
            this.messageList.push({ role: 'user', content: d.userContent, isThinking: false });
          }
          if (d.aiContent) {
            this.messageList.push({ role: 'ai', content: d.aiContent, isThinking: false });
          }
          if (d.roundNum != null && d.roundNum > this.roundNum) {
            this.roundNum = d.roundNum;
          }
        });
        this.scrollToBottom(true);
      } catch (e) {
        console.error("加载对话记录失败", e);
      }
    },

    // 切换会话
    handleSelectSession(id) {
      if (this.isAiReplying) {
        this.$message.warning("AI 正在回复中，请稍后切换会话");
        return;
      }
      this.activeSessionId = id;
      this.loadDialogues(id);
    },

    // 发送文字消息
    async handleSend() {
      const text = this.inputContent.trim();
      if (!text) return;
      if (this.isAiReplying) return;
      if (!this.isSessionActive) {
        this.$message.warning("该会话已结束，无法继续发送消息");
        return;
      }

      this.messageList.push({ role: 'user', content: text, isThinking: false });
      this.inputContent = "";
      this.scrollToBottom(true);

      await this.sendToAgent({ textContent: text });
    },

    // Enter 发送 / Shift+Enter 换行(中文输入法组字确认的 Enter 不拦截)
    handleInputKeyup(e) {
      if (e.shiftKey || e.isComposing) return;
      e.preventDefault();
      this.handleSend();
    },

    // TTS配音开关(持久化到localStorage)
    toggleMute() {
      this.muted = !this.muted;
      try {
        localStorage.setItem('aip_tts_muted', this.muted ? '1' : '0');
      } catch (err) { /* 隐私模式下忽略 */ }
      this.$message.info(this.muted ? '已关闭AI配音' : '已开启AI配音');
    },

    // 结束横幅"查看报告":拉取本场报告并弹窗
    async viewReport() {
      try {
        const res = await listMyReports();
        const mine = (res.data || []).find(r => r.sessionId === this.activeSessionId);
        if (mine) {
          this.reportData = mine;
          this.showReportDialog = true;
        } else {
          this.$message.warning('报告还在生成中，请稍后再试');
        }
      } catch (e) {
        this.$message.warning('获取报告失败，请稍后再试');
      }
    },

    // 侧栏得分徽标配色
    scoreLevelClass(score) {
      const s = Number(score || 0);
      if (s >= 80) return 'good';
      if (s >= 60) return 'mid';
      return 'low';
    },

    // 语音输入
    async handleVoiceInput() {
      if (this.isRecording) {
        this.stopRecording();
      } else {
        this.startRecording();
      }
    },

    // 开始录音
    async startRecording() {
      try {
        const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
        this.audioChunks = [];
        this.mediaRecorder = new MediaRecorder(stream, { mimeType: 'audio/webm' });

        this.mediaRecorder.ondataavailable = (e) => {
          if (e.data.size > 0) {
            this.audioChunks.push(e.data);
          }
        };

        this.mediaRecorder.onstop = async () => {
          // 停止所有音轨
          stream.getTracks().forEach(t => t.stop());

          if (this.audioChunks.length === 0) return;

          const audioBlob = new Blob(this.audioChunks, { type: 'audio/webm' });
          await this.sendVoiceMessage(audioBlob);
        };

        this.mediaRecorder.start();
        this.isRecording = true;
        this.recordingSeconds = 0;
        this.recordingTimer = setInterval(() => {
          this.recordingSeconds++;
          // 最长录音 120 秒自动停止
          if (this.recordingSeconds >= 120) {
            this.stopRecording();
          }
        }, 1000);
      } catch (e) {
        this.$message.error("无法访问麦克风，请检查浏览器权限设置");
        console.error("麦克风访问失败", e);
      }
    },

    // 停止录音
    stopRecording() {
      if (this.recordingTimer) {
        clearInterval(this.recordingTimer);
        this.recordingTimer = null;
      }
      if (this.mediaRecorder && this.mediaRecorder.state !== 'inactive') {
        this.mediaRecorder.stop();
      }
      this.isRecording = false;
    },

    // 发送语音消息
    async sendVoiceMessage(audioBlob) {
      this.messageList.push({ role: 'user', content: '🎤 语音消息 (' + this.recordingSeconds + 's)', isThinking: false });
      this.scrollToBottom();

      try {
        // 录音是webm格式,先转成ASR要求的24kHz单声道WAV再上传
        const wavBlob = await this.blobToWav24k(audioBlob);
        const audioFile = new File([wavBlob], 'recording_' + Date.now() + '.wav', { type: 'audio/wav' });
        const uploadRes = await uploadAudio(audioFile);
        const audioUrl = uploadRes.url;

        await this.sendToAgent({ audioUrl: audioUrl });
      } catch (e) {
        this.$message.error("语音上传失败，请重试");
        console.error("语音上传失败", e);
        // 移除语音消息占位
        this.messageList.pop();
      }
    },

    // 录音blob(webm/opus) → 24kHz单声道16bit WAV
    async blobToWav24k(blob) {
      const arrayBuf = await blob.arrayBuffer();
      const audioCtx = new (window.AudioContext || window.webkitAudioContext)();
      let decoded;
      try {
        decoded = await audioCtx.decodeAudioData(arrayBuf);
      } finally {
        if (audioCtx.close) audioCtx.close();
      }
      const targetRate = 24000;
      const length = Math.ceil(decoded.duration * targetRate);
      const offline = new (window.OfflineAudioContext || window.webkitOfflineAudioContext)(1, length, targetRate);
      const source = offline.createBufferSource();
      source.buffer = decoded;
      source.connect(offline.destination);
      source.start(0);
      const rendered = await offline.startRendering();
      const pcm = rendered.getChannelData(0);

      const dataSize = pcm.length * 2;
      const buf = new ArrayBuffer(44 + dataSize);
      const view = new DataView(buf);
      const writeStr = (p, s) => { for (let i = 0; i < s.length; i++) view.setUint8(p + i, s.charCodeAt(i)); };
      writeStr(0, 'RIFF');
      view.setUint32(4, 36 + dataSize, true);
      writeStr(8, 'WAVE');
      writeStr(12, 'fmt ');
      view.setUint32(16, 16, true);        // fmt块大小
      view.setUint16(20, 1, true);         // PCM格式
      view.setUint16(22, 1, true);         // 单声道
      view.setUint32(24, targetRate, true); // 采样率
      view.setUint32(28, targetRate * 2, true); // 字节率
      view.setUint16(32, 2, true);         // 块对齐
      view.setUint16(34, 16, true);        // 位深
      writeStr(36, 'data');
      view.setUint32(40, dataSize, true);
      let offset = 44;
      for (let i = 0; i < pcm.length; i++, offset += 2) {
        const s = Math.max(-1, Math.min(1, pcm[i]));
        view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7fff, true);
      }
      return new Blob([buf], { type: 'audio/wav' });
    },

    // 统一发送到 Agent(NDJSON流式:delta逐字上屏,done解锁收尾,tts单独播放)
    async sendToAgent(params) {
      this.isAiReplying = true;
      const aiMsgIndex = this.messageList.push({ role: 'ai', content: "", isThinking: true }) - 1;
      this.scrollToBottom(true);

      this.roundNum++;

      try {
        const resp = await fetch(process.env.VUE_APP_BASE_API + '/api/control/chat', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Authorization': 'Bearer ' + getToken()
          },
          body: JSON.stringify({
            sessionId: this.activeSessionId,
            roundNum: this.roundNum,
            textContent: params.textContent || null,
            audioUrl: params.audioUrl || null
          })
        });

        // 校验失败(会话无效/无权)时后端返回普通JSON——此时流还没开始
        const contentType = resp.headers.get('content-type') || '';
        if (!resp.ok || contentType.indexOf('application/json') !== -1) {
          let errBody = {};
          try { errBody = await resp.json(); } catch (e) { /* 响应体不是JSON时忽略 */ }
          throw new Error(errBody.msg || ('请求失败(' + resp.status + ')'));
        }

        // 逐行读NDJSON事件流
        const reader = resp.body.getReader();
        const decoder = new TextDecoder('utf-8');
        let buf = '';
        let fullText = '';
        let doneData = null;
        let streamError = null;

        const handleEvent = (ev) => {
          if (ev.type === 'delta') {
            if (this.messageList[aiMsgIndex].isThinking) {
              this.messageList[aiMsgIndex].isThinking = false;
            }
            fullText += ev.content || '';
            this.messageList[aiMsgIndex].content = fullText;
            this.scrollToBottom();
          } else if (ev.type === 'done') {
            doneData = ev;
            // 以服务端最终结果为准(纠正增量抽取可能的偏差)
            if (ev.aiReply) {
              fullText = ev.aiReply;
              this.messageList[aiMsgIndex].content = ev.aiReply;
            }
            this.messageList[aiMsgIndex].isThinking = false;
            this.scrollToBottom();
          } else if (ev.type === 'tts') {
            this.playTtsAudio(ev.ttsAudioBase64);
          } else if (ev.type === 'error') {
            streamError = ev.message || 'AI 思考时出现了问题，请重试。';
          }
        };

        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          buf += decoder.decode(value, { stream: true });
          let idx;
          while ((idx = buf.indexOf('\n')) >= 0) {
            const line = buf.slice(0, idx);
            buf = buf.slice(idx + 1);
            if (line.trim()) {
              try { handleEvent(JSON.parse(line)); } catch (e) { console.warn('忽略无法解析的流事件', line); }
            }
          }
        }
        if (buf.trim()) {
          try { handleEvent(JSON.parse(buf.trim())); } catch (e) { /* 尾行解析失败忽略 */ }
        }

        if (streamError) throw new Error(streamError);
        if (!doneData) throw new Error('AI服务连接中断，请重试');

        // AI判定面试结束 → 自动结束(不await,避免报告轮询期间锁住会话切换)
        if (doneData.isFinished) {
          this.doEndInterview();
        }
      } catch (e) {
        console.error('对话流失败', e);
        this.messageList[aiMsgIndex].isThinking = false;
        this.messageList[aiMsgIndex].content = e.message || '抱歉，AI 思考时出现了问题，请重试。';
        this.roundNum--;
      } finally {
        this.isAiReplying = false;
      }
    },

    // 播放 TTS 音频(配音开关关闭时静默)
    playTtsAudio(base64Audio) {
      if (!base64Audio || this.muted) return;
      try {
        const audio = new Audio('data:audio/wav;base64,' + base64Audio);
        audio.play().catch(e => console.warn("TTS 自动播放被浏览器拦截", e));
      } catch (e) {
        console.warn("TTS 播放失败", e);
      }
    },

    // 结束面试
    handleEndInterview() {
      if (!this.isSessionActive) {
        this.$message.info("该会话已结束");
        return;
      }
      this.$confirm('确定要结束当前的面试吗？结束之后将生成面试报告。', '提示', {
        confirmButtonText: '确定结束',
        cancelButtonText: '继续面试',
        type: 'warning'
      }).then(() => {
        this.doEndInterview();
      }).catch(() => {});
    },

    // 调用结束接口(后端立即返回,报告改为后台生成)
    async doEndInterview() {
      if (this.endLoading) return;
      this.endLoading = true;
      // 记住刚结束的会话ID:loadSessions 会重选会话,轮询不能被它影响
      const endedId = this.activeSessionId;
      try {
        await endInterview(endedId);
        this.$message.success("面试已结束，报告生成中…");
        this.loadSessions();
        // 轮询等待后台生成的报告并弹窗展示
        await this.pollForReport(endedId);
      } catch (e) {
        console.error("结束面试失败", e);
        this.$message.error("结束面试失败，请重试");
      } finally {
        this.endLoading = false;
      }
    },

    // 轮询报告(后端异步生成,通常10~40秒;超时给出兜底提示,可在报告管理重新生成)
    async pollForReport(sessionId) {
      const sid = sessionId || this.activeSessionId;
      const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
      for (let i = 0; i < 40; i++) { // 最多等120秒
        await sleep(3000);
        if (this._isDestroyed) return;
        try {
          const res = await listMyReports();
          const mine = (res.data || []).find(r => r.sessionId === sid);
          if (mine) {
            this.reportData = mine;
            this.showReportDialog = true;
            return;
          }
        } catch (e) {
          console.warn("轮询报告失败，继续重试", e); // 网络抖动不中断轮询
        }
      }
      if (!this._isDestroyed) {
        this.$message.warning("面试已结束，但报告生成较慢或失败，稍后可在报告管理中查看");
      }
    },

    // 滚动到底部:force=强制(发消息/切会话);默认仅在接近底部时跟随,不打断上翻阅读
    scrollToBottom(force) {
      this.$nextTick(() => {
        const box = this.$refs.chatBox;
        if (!box) return;
        const nearBottom = box.scrollHeight - box.scrollTop - box.clientHeight < 100;
        if (force || nearBottom) {
          box.scrollTop = box.scrollHeight;
          this.atBottom = true;
        }
      });
    },

    // 滚动事件:维护"是否在底部"状态,控制"回到底部"悬浮按钮显隐
    handleChatScroll() {
      const box = this.$refs.chatBox;
      if (!box) return;
      this.atBottom = box.scrollHeight - box.scrollTop - box.clientHeight < 100;
    },

    jumpToLatest() {
      this.scrollToBottom(true);
    },

    // 处理文本换行显示
    formatText(text) {
      if (!text) return "";
      return text.replace(/\n/g, "<br>");
    }
  }
};
</script>

<style scoped>
/* 整个容器铺满，采用柔和的背景色 */
.chat-container {
  display: flex;
  height: calc(100vh - 84px); /* 减去若依 Navbar 和 TagsView 的高度 */
  background-color: #f0f2f5;
  padding: 20px;
  box-sizing: border-box;
}

/* 左侧侧边栏 */
.sidebar {
  width: 280px;
  background-color: #fff;
  border-radius: 8px;
  box-shadow: 0 2px 12px 0 rgba(0,0,0,0.05);
  margin-right: 20px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.sidebar-header {
  padding: 15px 20px;
  border-bottom: 1px solid #ebeef5;
  font-weight: bold;
  font-size: 16px;
  color: #303133;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.session-list {
  flex: 1;
  overflow-y: auto;
}

.session-item {
  padding: 15px 20px;
  border-bottom: 1px solid #fafafa;
  cursor: pointer;
  transition: all 0.3s;
}

.session-item:hover {
  background-color: #f5f7fa;
}

.session-item.active {
  background-color: #ecf5ff;
  border-left: 4px solid #409EFF;
}

.session-title {
  font-size: 14px;
  color: #303133;
  margin-bottom: 5px;
}

.session-time {
  font-size: 12px;
  color: #909399;
}

/* 右侧主聊天区 */
.main-chat {
  flex: 1;
  background-color: #fff;
  border-radius: 8px;
  box-shadow: 0 2px 12px 0 rgba(0,0,0,0.05);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-header {
  height: 60px;
  padding: 0 20px;
  border-bottom: 1px solid #ebeef5;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.chat-title {
  font-size: 16px;
  font-weight: bold;
  color: #303133;
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex-wrap: wrap;
}

.chat-header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

/* 消息区容器(相对定位,承载"回到底部"悬浮按钮) */
.chat-body {
  flex: 1;
  min-height: 0;
  display: flex;
  position: relative;
}

/* 消息滚动区 */
.chat-box {
  flex: 1;
  padding: 20px;
  overflow-y: auto;
  background-color: #f7f8fa;
}

.message-row {
  display: flex;
  margin-bottom: 20px;
}

.message-row.is-user {
  justify-content: flex-end;
}

.message-row.is-ai {
  justify-content: flex-start;
}

/* 头像 */
.avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  display: flex;
  justify-content: center;
  align-items: center;
  font-weight: bold;
  font-size: 14px;
  flex-shrink: 0;
}

.ai-avatar {
  background-color: #1890ff;
  color: white;
  margin-right: 15px;
}

.user-avatar {
  background-color: #67C23A;
  color: white;
  margin-left: 15px;
}

/* 气泡样式 */
.message-bubble {
  max-width: 60%;
  padding: 12px 16px;
  border-radius: 8px;
  font-size: 14px;
  line-height: 1.6;
  word-wrap: break-word;
}

.is-user .message-bubble {
  background-color: #95ec69; /* 微信绿 */
  color: #333;
  border-top-right-radius: 2px;
}

.is-ai .message-bubble {
  background-color: #fff;
  color: #333;
  border: 1px solid #ebeef5;
  border-top-left-radius: 2px;
}

/* 输入区 */
.chat-input-area {
  padding: 15px 20px;
  border-top: 1px solid #ebeef5;
  background-color: #fff;
}

.input-actions {
  margin-top: 10px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.recording-hint {
  color: #F56C6C;
  font-size: 13px;
  margin-left: 10px;
  animation: blink 1s infinite;
}

@keyframes blink {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.5; }
}

/* === AI 思考中的动态省略号动画 === */
.thinking-dots {
  display: flex;
  align-items: center;
  height: 22px;
}

.thinking-dots span {
  display: inline-block;
  width: 6px;
  height: 6px;
  margin: 0 2px;
  background-color: #909399;
  border-radius: 50%;
  animation: typing 1.4s infinite ease-in-out both;
}

.thinking-dots span:nth-child(1) { animation-delay: -0.32s; }
.thinking-dots span:nth-child(2) { animation-delay: -0.16s; }

@keyframes typing {
  0%, 80%, 100% { transform: scale(0); opacity: 0.5; }
  40% { transform: scale(1); opacity: 1; }
}

/* === 界面优化:结束横幅 / 回到底部 / 侧栏得分 / 输入提示 === */

/* 会话结束状态横幅 */
.ended-banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 20px;
  background-color: #ecf5ff;
  border-top: 1px solid #d9ecff;
  font-size: 13px;
  color: #303133;
}

.ended-text i {
  color: #409eff;
  margin-right: 4px;
}

.ended-actions {
  display: flex;
  gap: 8px;
}

/* "回到底部"悬浮按钮 */
.jump-latest {
  position: absolute;
  right: 24px;
  bottom: 18px;
  border: none;
  outline: none;
  cursor: pointer;
  background-color: #409eff;
  color: #fff;
  font-size: 12px;
  padding: 6px 12px;
  border-radius: 16px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.15);
  z-index: 5;
}

.jump-latest:hover {
  background-color: #66b1ff;
}

/* 侧栏已结束会话的得分徽标 */
.score-badge {
  display: inline-block;
  min-width: 40px;
  padding: 0 6px;
  margin-left: 6px;
  border-radius: 8px;
  font-size: 12px;
  color: #fff;
  text-align: center;
  line-height: 18px;
}

.score-badge.good { background-color: #67c23a; }
.score-badge.mid { background-color: #e6a23c; }
.score-badge.low { background-color: #f56c6c; }

/* 空状态:无任何面试记录时的引导(不自动弹窗,由用户主动开始) */
.chat-empty {
  height: 100%;
  min-height: 280px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.chat-empty-icon {
  font-size: 56px;
  color: #c0c4cc;
  margin-bottom: 16px;
}

.chat-empty-text {
  margin: 0 0 20px;
  font-size: 14px;
  color: #909399;
}

/* 输入区左侧:语音按钮 + 键盘提示 */
.input-actions-left {
  display: flex;
  align-items: center;
}

.input-hint {
  font-size: 12px;
  color: #c0c4cc;
  margin-left: 12px;
  user-select: none;
}
</style>
