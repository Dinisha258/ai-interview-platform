package com.ruoyi.aip.service.impl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.aip.domain.AipInterviewDialogue;
import com.ruoyi.aip.domain.AipInterviewReport;
import com.ruoyi.aip.domain.AipPosition;
import com.ruoyi.aip.domain.AipQuestion;
import com.ruoyi.aip.domain.dto.AgentChatReqDTO;
import com.ruoyi.aip.domain.dto.AgentReportReqDTO;
import com.ruoyi.aip.domain.dto.AgentReportRespDTO;
import com.ruoyi.aip.domain.dto.InterviewChatDTO;
import com.ruoyi.aip.domain.dto.StartInterviewDTO;
import com.ruoyi.aip.mapper.AipInterviewDialogueMapper;
import com.ruoyi.aip.mapper.AipInterviewReportMapper;
import com.ruoyi.aip.mapper.AipPositionMapper;
import com.ruoyi.aip.mapper.AipQuestionMapper;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import com.ruoyi.aip.mapper.AipInterviewSessionMapper;
import com.ruoyi.aip.domain.AipInterviewSession;
import com.ruoyi.aip.service.IAipInterviewSessionService;
import org.springframework.web.client.RestTemplate;

/**
 * 面试会话流水Service业务层处理
 *
 * @author ruoyi
 * @date 2026-03-31
 */
@Service
public class AipInterviewSessionServiceImpl implements IAipInterviewSessionService
{
    private static final Logger log = LoggerFactory.getLogger(AipInterviewSessionServiceImpl.class);

    @Autowired
    private AipInterviewSessionMapper aipInterviewSessionMapper;

    @Autowired
    private RedisCache redisCache;

    /** 复用的HTTP客户端:原实现每轮聊天new一个RestTemplate且无超时,连接不复用、还可能永久挂起 */
    private static final RestTemplate REST_TEMPLATE = createRestTemplate();

    private static RestTemplate createRestTemplate() {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);      // 连Agent最多等5秒
        factory.setReadTimeout(150000);       // LLM聊天/报告生成可能较慢,读超时放宽到150秒
        return new RestTemplate(factory);
    }

    @Autowired
    private AipInterviewDialogueMapper dialogueMapper;

    @Autowired
    private AipPositionMapper positionMapper;

    @Autowired
    private AipInterviewReportMapper reportMapper;

    @Autowired
    private AipQuestionMapper questionMapper;

    @Autowired
    @Qualifier("threadPoolTaskExecutor")
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Value("${aip.agent.url}")
    private String agentUrl;

    @Value("${aip.agent.token:}")
    private String agentToken;

    @Value("${aip.redis.ctx-prefix}")
    private String redisCtxPrefix;

    /**
     * 组装带内部鉴权头的请求体:Agent端校验 X-Agent-Token,
     * 防止他人直连Agent的8000端口绕过后端烧LLM额度
     */
    private <T> org.springframework.http.HttpEntity<T> buildAgentEntity(T body) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        if (StringUtils.isNotEmpty(agentToken)) {
            headers.set("X-Agent-Token", agentToken);
        }
        return new org.springframework.http.HttpEntity<>(body, headers);
    }

    /**
     * 查询面试会话流水
     *
     * @param id 面试会话流水主键
     * @return 面试会话流水
     */
    @Override
    public AipInterviewSession selectAipInterviewSessionById(Long id)
    {
        return aipInterviewSessionMapper.selectAipInterviewSessionById(id);
    }

    /**
     * 查询面试会话流水列表
     *
     * @param aipInterviewSession 面试会话流水
     * @return 面试会话流水
     */
    @Override
    public List<AipInterviewSession> selectAipInterviewSessionList(AipInterviewSession aipInterviewSession)
    {
        return aipInterviewSessionMapper.selectAipInterviewSessionList(aipInterviewSession);
    }

    /**
     * 查询有面试会话的候选人(搜索栏"面试人"下拉,可按岗位过滤)
     *
     * @param positionId 岗位ID(可空=全部)
     * @return 候选人列表 [userId, nickName, userName]
     */
    @Override
    public List<java.util.Map<String, Object>> selectSessionUsers(Long positionId)
    {
        return aipInterviewSessionMapper.selectSessionUsers(positionId);
    }

    /**
     * 新增面试会话流水
     *
     * @param aipInterviewSession 面试会话流水
     * @return 结果
     */
    @Override
    public int insertAipInterviewSession(AipInterviewSession aipInterviewSession)
    {
        aipInterviewSession.setCreateTime(DateUtils.getNowDate());
        return aipInterviewSessionMapper.insertAipInterviewSession(aipInterviewSession);
    }

    /**
     * 修改面试会话流水
     *
     * @param aipInterviewSession 面试会话流水
     * @return 结果
     */
    @Override
    public int updateAipInterviewSession(AipInterviewSession aipInterviewSession)
    {
        aipInterviewSession.setUpdateTime(DateUtils.getNowDate());
        return aipInterviewSessionMapper.updateAipInterviewSession(aipInterviewSession);
    }

    /**
     * 批量删除面试会话流水
     *
     * @param ids 需要删除的面试会话流水主键
     * @return 结果
     */
    @Override
    public int deleteAipInterviewSessionByIds(Long[] ids)
    {
        return aipInterviewSessionMapper.deleteAipInterviewSessionByIds(ids);
    }

    /**
     * 删除面试会话流水信息
     *
     * @param id 面试会话流水主键
     * @return 结果
     */
    @Override
    public int deleteAipInterviewSessionById(Long id)
    {
        return aipInterviewSessionMapper.deleteAipInterviewSessionById(id);
    }

    /**
     * 开启面试会话
     */
    @Override
    public Long startInterview(Long userId, StartInterviewDTO startDTO)
    {
        // 1. 并发检查：查询该用户是否有状态为进行中(0)的会话
        AipInterviewSession activeSession = aipInterviewSessionMapper.selectActiveSessionByUserId(userId);

        // 如果有未完成的会话，直接返回其ID，前端拿到后可以恢复进度
        if (activeSession != null) {
            return activeSession.getId();
        }

        // 2. 创建新会话
        AipInterviewSession newSession = new AipInterviewSession();
        newSession.setUserId(userId);
        newSession.setPositionId(startDTO.getPositionId());
        newSession.setTargetLevel(startDTO.getTargetLevel());
        newSession.setStatus(0); // 0-进行中
        newSession.setStartTime(DateUtils.getNowDate());
        newSession.setCreateBy(SecurityUtils.getUsername());
        newSession.setCreateTime(DateUtils.getNowDate());

        // 3. 落库
        aipInterviewSessionMapper.insertAipInterviewSession(newSession);

        // 4. 返回主键 ID
        return newSession.getId();
    }


    /**
     * 聊天前置校验(同步):会话存在、进行中、归属当前用户。
     * 失败抛ServiceException,走全局异常处理器返回普通JSON(此时流尚未开始)。
     */
    @Override
    public void assertChatable(Long sessionId) {
        AipInterviewSession session = aipInterviewSessionMapper.selectAipInterviewSessionById(sessionId);
        if (session == null || session.getStatus() != 0) {
            throw new ServiceException("会话不存在或已结束");
        }
        // 归属校验:会话ID是自增的可被遍历,候选人只能操作自己的会话(防IDOR)
        if (session.getUserId() == null || !session.getUserId().equals(SecurityUtils.getUserId())) {
            throw new ServiceException("无权操作该面试会话");
        }
    }

    /**
     * 核心问答调度逻辑(流式):从Agent读NDJSON事件边收边转发给前端;
     * 收到done事件立即闭环Redis+同步落库(保证前端拿到done触发end时报告不缺最后一轮)。
     */
    @Override
    public void processChatStream(InterviewChatDTO chatDTO, OutputStream out) {
        Long sessionId = chatDTO.getSessionId();

        // 1. 查会话元数据(assertChatable刚校验过,这里再取岗位/等级)
        AipInterviewSession session = aipInterviewSessionMapper.selectAipInterviewSessionById(sessionId);
        if (session == null || session.getStatus() != 0) {
            safeWrite(out, errorEvent("会话不存在或已结束"));
            return;
        }
        AipPosition position = positionMapper.selectAipPositionById(session.getPositionId());
        String positionName = position != null ? position.getName() : "未知岗位";

        // 2. Redis历史:过期则从数据库重建,并追加本轮user消息(失败时回滚)
        String cacheKey = redisCtxPrefix + sessionId;
        List<AgentChatReqDTO.ChatMessageDTO> historyList = redisCache.getCacheList(cacheKey);
        if (historyList == null || historyList.isEmpty()) {
            historyList = rebuildHistoryFromDb(sessionId);
        }
        String userContent = chatDTO.getTextContent();
        if (StringUtils.isEmpty(userContent) && StringUtils.isNotEmpty(chatDTO.getAudioUrl())) {
            userContent = "(语音输入)";
        }
        historyList.add(new AgentChatReqDTO.ChatMessageDTO("user", userContent));

        // 3. 组装给 FastAPI 的请求包(流式模式)
        AgentChatReqDTO agentReq = new AgentChatReqDTO();
        agentReq.setSessionId(sessionId);
        agentReq.setCurrentInput(chatDTO.getTextContent());
        agentReq.setAudioUrl(chatDTO.getAudioUrl());
        agentReq.setPositionName(positionName);
        agentReq.setTargetLevel(session.getTargetLevel());
        agentReq.setPositionId(session.getPositionId());
        agentReq.setStream(Boolean.TRUE);
        // 传给大模型最近的 8 条记录作为记忆
        agentReq.setHistory(historyList.size() > 8 ? historyList.subList(historyList.size() - 8, historyList.size()) : historyList);
        // 传该岗位题库,让AI优先从题库选题、参考标准答案打分
        agentReq.setQuestions(buildQuestionDTOs(session.getPositionId()));

        // 4. 流式调用Agent,边读边转发(可变状态用数组承载以满足effectively-final)
        final List<AgentChatReqDTO.ChatMessageDTO> finalHistory = historyList;
        final String finalUserContent = userContent;
        final String finalCacheKey = cacheKey;
        final boolean[] donePersisted = {false};
        final boolean[] errorForwarded = {false};
        final boolean[] clientGone = {false};
        final String[] agentError = {null};

        try {
            REST_TEMPLATE.execute(agentUrl, HttpMethod.POST,
                    request -> {
                        // 请求回调:手动写token头+JSON体(不走消息转换器,响应侧流式读取)
                        buildAgentEntity(agentReq).getHeaders()
                                .forEach((name, values) -> request.getHeaders().put(name, values));
                        request.getBody().write(JSON.toJSONString(agentReq).getBytes(StandardCharsets.UTF_8));
                    },
                    response -> {
                BufferedReader reader = new BufferedReader(new InputStreamReader(response.getBody(), StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty()) {
                        continue;
                    }
                    // 先转发给前端;浏览器提前断开则停止写入,但继续读完以便落库
                    if (!clientGone[0]) {
                        try {
                            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                            out.flush();
                        } catch (IOException e) {
                            clientGone[0] = true;
                        }
                    }
                    // 再记账
                    try {
                        JSONObject ev = JSON.parseObject(line);
                        String type = ev.getString("type");
                        if ("done".equals(type) && !donePersisted[0]) {
                            if (StringUtils.isEmpty(ev.getString("aiReply"))) {
                                agentError[0] = "AI返回内容为空";
                            } else {
                                donePersisted[0] = true;
                                persistRoundOnDone(sessionId, chatDTO, ev, finalHistory, finalUserContent, finalCacheKey);
                            }
                        } else if ("error".equals(type)) {
                            errorForwarded[0] = true;
                            agentError[0] = ev.getString("message");
                        }
                    } catch (Exception parseEx) {
                        // 单行解析失败不影响转发
                    }
                }
                return null;
            });
        } catch (Exception e) {
            agentError[0] = e.getMessage();
        }

        // 5. 没拿到done=本轮失败:回滚user消息,并补发error事件(Agent发过就不重复)
        if (!donePersisted[0]) {
            rollbackUserMessage(finalHistory, finalCacheKey);
            if (!errorForwarded[0]) {
                String msg = StringUtils.isNotEmpty(agentError[0])
                        ? "AI 大脑思考异常，请稍后再试：" + agentError[0]
                        : "AI服务连接中断，请稍后再试";
                safeWrite(out, errorEvent(msg));
            }
        }
    }

    /**
     * done事件到达即落库:Redis闭环 + 对话记录同步插入(单行INSERT毫秒级),
     * 让前端拿到done触发end时,报告生成所需数据已就位。
     */
    private void persistRoundOnDone(Long sessionId, InterviewChatDTO chatDTO, JSONObject ev,
                                    List<AgentChatReqDTO.ChatMessageDTO> historyList,
                                    String userContent, String cacheKey) {
        String aiReply = ev.getString("aiReply");
        // 1) Redis闭环
        historyList.add(new AgentChatReqDTO.ChatMessageDTO("ai", aiReply));
        redisCache.deleteObject(cacheKey);
        redisCache.setCacheList(cacheKey, historyList);
        redisCache.expire(cacheKey, 2, java.util.concurrent.TimeUnit.HOURS);

        // 2) 对话记录落库(失败只记日志,不影响已发出的回复)
        try {
            AipInterviewDialogue dialogueLog = new AipInterviewDialogue();
            dialogueLog.setSessionId(sessionId);
            dialogueLog.setRoundNum(chatDTO.getRoundNum());
            dialogueLog.setUserContent(userContent);
            dialogueLog.setAudioUrl(chatDTO.getAudioUrl());
            dialogueLog.setAiContent(aiReply);
            Double score = ev.getDouble("turnScore");
            dialogueLog.setTurnScore(score != null ? java.math.BigDecimal.valueOf(score) : java.math.BigDecimal.ZERO);
            dialogueLog.setVoiceFeatures(ev.getString("voiceFeatures"));
            dialogueLog.setCreateTime(DateUtils.getNowDate());
            dialogueMapper.insertAipInterviewDialogue(dialogueLog);
        } catch (Exception e) {
            log.error("对话记录落库失败 sessionId={} round={}", sessionId, chatDTO.getRoundNum(), e);
        }
    }

    /**
     * Agent调用失败:移除本轮user消息,恢复Redis历史(防止脏数据)
     */
    private void rollbackUserMessage(List<AgentChatReqDTO.ChatMessageDTO> historyList, String cacheKey) {
        if (!historyList.isEmpty()) {
            historyList.remove(historyList.size() - 1);
        }
        redisCache.deleteObject(cacheKey);
        if (!historyList.isEmpty()) {
            redisCache.setCacheList(cacheKey, historyList);
        }
    }

    private String errorEvent(String message) {
        JSONObject ev = new JSONObject();
        ev.put("type", "error");
        ev.put("message", message);
        return ev.toJSONString() + "\n";
    }

    /**
     * 尽力写出一行(前端可能已断开,失败忽略)
     */
    private void safeWrite(OutputStream out, String line) {
        try {
            out.write(line.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (IOException e) {
            // 前端断开,忽略
        }
    }

    /**
     * 结束面试会话:置状态为已完成,并同步生成评估报告
     */
    @Override
    public void endInterview(Long sessionId) {
        AipInterviewSession session = aipInterviewSessionMapper.selectAipInterviewSessionById(sessionId);
        if (session == null) {
            throw new ServiceException("会话不存在");
        }
        if (session.getStatus() != 0) {
            throw new ServiceException("该会话已结束");
        }
        // 归属校验:只能结束自己的会话(防IDOR)
        if (session.getUserId() == null || !session.getUserId().equals(SecurityUtils.getUserId())) {
            throw new ServiceException("无权操作该面试会话");
        }
        AipInterviewSession update = new AipInterviewSession();
        update.setId(sessionId);
        update.setStatus(1);
        update.setEndTime(DateUtils.getNowDate());
        update.setUpdateBy(SecurityUtils.getUsername());
        update.setUpdateTime(DateUtils.getNowDate());
        aipInterviewSessionMapper.updateAipInterviewSession(update);

        // 报告改为后台生成:原先同步等LLM(读超时上限150秒),结束接口会卡到用户超时才返回
        threadPoolTaskExecutor.execute(() -> {
            try {
                generateReport(sessionId, session);
            } catch (Exception e) {
                log.warn("面试会话{}报告生成失败: {}", sessionId, e.getMessage());
            }
        });
    }

    /**
     * 生成面试评估报告:
     * 1. 查整场对话记录 → 2. 调 Agent 报告接口 → 3. 报告落库 + 回填会话总分
     * @return 新报告ID;无对话记录跳过时返回null;Agent调用失败时抛异常(旧报告不受影响)
     */
    private Long generateReport(Long sessionId, AipInterviewSession session) {
        // 1. 查整场对话记录(按轮次排序)
        AipInterviewDialogue query = new AipInterviewDialogue();
        query.setSessionId(sessionId);
        List<AipInterviewDialogue> dialogues = dialogueMapper.selectAipInterviewDialogueList(query);
        if (dialogues == null || dialogues.isEmpty()) {
            log.info("面试会话{}无对话记录,跳过报告生成", sessionId);
            return null;
        }

        // 查岗位名(岗位可能已被删除,做个兜底)
        AipPosition position = positionMapper.selectAipPositionById(session.getPositionId());
        String positionName = position != null ? position.getName() : "未知岗位";

        // 2. 组装对话消息列表:一行对话记录 = 一条user回答 + 一条ai提问
        List<AgentReportReqDTO.ChatMessageDTO> messages = new ArrayList<>();
        dialogues.stream()
                .sorted(Comparator.comparing(AipInterviewDialogue::getCreateTime))
                .forEach(d -> {
                    if (StringUtils.isNotEmpty(d.getUserContent())) {
                        messages.add(new AgentReportReqDTO.ChatMessageDTO("user", d.getUserContent()));
                    }
                    if (StringUtils.isNotEmpty(d.getAiContent())) {
                        messages.add(new AgentReportReqDTO.ChatMessageDTO("ai", d.getAiContent()));
                    }
                });

        AgentReportReqDTO reportReq = new AgentReportReqDTO();
        reportReq.setSessionId(sessionId);
        reportReq.setPositionName(positionName);
        reportReq.setTargetLevel(session.getTargetLevel());
        reportReq.setDialogues(messages);
        // 岗位题库一并传入,报告打分时可对照标准答案
        reportReq.setQuestions(buildQuestionDTOs(session.getPositionId()));
        // 聚合各轮语音特征(表达状态维度打分依据)
        StringBuilder voiceFeatures = new StringBuilder();
        for (AipInterviewDialogue d : dialogues) {
            if (StringUtils.isNotEmpty(d.getVoiceFeatures())) {
                if (voiceFeatures.length() > 0) {
                    voiceFeatures.append(" / ");
                }
                voiceFeatures.append("第").append(d.getRoundNum()).append("轮:").append(d.getVoiceFeatures());
            }
        }
        reportReq.setVoiceFeatures(voiceFeatures.toString());

        // 3. 调用 Python Agent 的报告接口(配置里的 /chat 换成 /report)
        String reportUrl = agentUrl.replace("/chat", "/report");
        ResponseEntity<AgentReportRespDTO> response = REST_TEMPLATE.postForEntity(reportUrl, buildAgentEntity(reportReq), AgentReportRespDTO.class);
        AgentReportRespDTO reportResp = response.getBody();
        if (reportResp == null) {
            throw new ServiceException("报告服务无响应");
        }

        // 4. 报告落库
        AipInterviewReport report = new AipInterviewReport();
        report.setSessionId(sessionId);
        report.setRadarDimensions(reportResp.getRadarDimensions());
        report.setHighlights(reportResp.getHighlights());
        report.setWeaknesses(reportResp.getWeaknesses());
        report.setLearningAdvice(reportResp.getLearningAdvice());
        report.setCreateTime(DateUtils.getNowDate());
        reportMapper.insertAipInterviewReport(report);

        // 5. 回填会话总分
        AipInterviewSession scoreUpdate = new AipInterviewSession();
        scoreUpdate.setId(sessionId);
        scoreUpdate.setTotalScore(reportResp.getTotalScore());
        aipInterviewSessionMapper.updateAipInterviewSession(scoreUpdate);

        log.info("面试会话{}评估报告生成成功,总分: {}", sessionId, reportResp.getTotalScore());
        return report.getId();
    }

    /**
     * 重新生成某会话的评估报告(报告管理页"重新生成"按钮):
     * 先生成新报告,成功后才删旧报告并覆盖总分——LLM失败时原报告原分数完好保留。
     */
    @Override
    public void regenerateReport(Long sessionId) {
        AipInterviewSession session = aipInterviewSessionMapper.selectAipInterviewSessionById(sessionId);
        if (session == null) {
            throw new ServiceException("会话不存在");
        }
        Long newReportId;
        try {
            newReportId = generateReport(sessionId, session);
        } catch (Exception e) {
            log.warn("会话{}重新生成报告失败: {}", sessionId, e.getMessage());
            throw new ServiceException("报告生成失败,原报告已保留:" + e.getMessage());
        }
        if (newReportId == null) {
            throw new ServiceException("该会话无对话记录,无法生成报告");
        }
        // 新报告已落库,清理该会话的旧报告(只保留最新一份)
        reportMapper.deleteOtherReports(sessionId, newReportId);
    }

    /**
     * Redis上下文丢失(过期/被清)时,从数据库对话记录重建AI记忆。
     * 顺序:按轮次,每轮先user回答后AI回复,与Redis中的结构保持一致。
     */
    private List<AgentChatReqDTO.ChatMessageDTO> rebuildHistoryFromDb(Long sessionId) {
        List<AgentChatReqDTO.ChatMessageDTO> history = new ArrayList<>();
        AipInterviewDialogue query = new AipInterviewDialogue();
        query.setSessionId(sessionId);
        List<AipInterviewDialogue> dialogues = dialogueMapper.selectAipInterviewDialogueList(query);
        if (dialogues == null || dialogues.isEmpty()) {
            return history;
        }
        dialogues.sort(Comparator
                .comparing(AipInterviewDialogue::getRoundNum, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(AipInterviewDialogue::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));
        for (AipInterviewDialogue d : dialogues) {
            if (StringUtils.isNotEmpty(d.getUserContent())) {
                history.add(new AgentChatReqDTO.ChatMessageDTO("user", d.getUserContent()));
            }
            if (StringUtils.isNotEmpty(d.getAiContent())) {
                history.add(new AgentChatReqDTO.ChatMessageDTO("ai", d.getAiContent()));
            }
        }
        log.info("会话{}的Redis上下文已过期,从数据库重建AI记忆{}条", sessionId, history.size());
        return history;
    }

    /**
     * 查岗位题库并转成DTO(最多20题,供Agent选题出题与打分参考)
     */
    private List<AgentChatReqDTO.QuestionDTO> buildQuestionDTOs(Long positionId) {
        List<AgentChatReqDTO.QuestionDTO> result = new ArrayList<>();
        AipQuestion query = new AipQuestion();
        query.setPositionId(positionId);
        List<AipQuestion> questions = questionMapper.selectAipQuestionList(query);
        if (questions == null || questions.isEmpty()) {
            return result;
        }
        int limit = Math.min(questions.size(), 20);
        for (int i = 0; i < limit; i++) {
            AipQuestion q = questions.get(i);
            result.add(new AgentChatReqDTO.QuestionDTO(q.getType(), q.getDifficulty(), q.getContent(), q.getAnswer()));
        }
        return result;
    }
}
