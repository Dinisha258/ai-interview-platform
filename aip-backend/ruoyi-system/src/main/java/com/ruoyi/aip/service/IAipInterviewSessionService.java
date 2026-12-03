package com.ruoyi.aip.service;

import java.util.List;
import com.ruoyi.aip.domain.AipInterviewSession;
import com.ruoyi.aip.domain.dto.AgentChatRespDTO;
import com.ruoyi.aip.domain.dto.InterviewChatDTO;
import com.ruoyi.aip.domain.dto.StartInterviewDTO;

/**
 * 面试会话流水Service接口
 *
 * @author ruoyi
 * @date 2026-03-31
 */
public interface IAipInterviewSessionService
{
    /**
     * 查询面试会话流水
     *
     * @param id 面试会话流水主键
     * @return 面试会话流水
     */
    public AipInterviewSession selectAipInterviewSessionById(Long id);

    /**
     * 查询面试会话流水列表
     *
     * @param aipInterviewSession 面试会话流水
     * @return 面试会话流水集合
     */
    public List<AipInterviewSession> selectAipInterviewSessionList(AipInterviewSession aipInterviewSession);

    /**
     * 查询有面试会话的候选人(搜索栏"面试人"下拉,可按岗位过滤)
     *
     * @param positionId 岗位ID(可空=全部)
     * @return 候选人列表 [userId, nickName, userName]
     */
    public List<java.util.Map<String, Object>> selectSessionUsers(Long positionId);

    /**
     * 新增面试会话流水
     *
     * @param aipInterviewSession 面试会话流水
     * @return 结果
     */
    public int insertAipInterviewSession(AipInterviewSession aipInterviewSession);

    /**
     * 修改面试会话流水
     *
     * @param aipInterviewSession 面试会话流水
     * @return 结果
     */
    public int updateAipInterviewSession(AipInterviewSession aipInterviewSession);

    /**
     * 批量删除面试会话流水
     *
     * @param ids 需要删除的面试会话流水主键集合
     * @return 结果
     */
    public int deleteAipInterviewSessionByIds(Long[] ids);

    /**
     * 删除面试会话流水信息
     *
     * @param id 面试会话流水主键
     * @return 结果
     */
    public int deleteAipInterviewSessionById(Long id);

    /**
     * 开启面试会话
     * * @param userId 学生ID
     * @param startDTO 请求参数
     * @return 会话主键ID
     */
    public Long startInterview(Long userId, StartInterviewDTO startDTO);

    /**
     * 聊天前置校验(同步执行,失败抛ServiceException走全局异常处理):
     * 会话存在、进行中、且属于当前登录人
     * @param sessionId 会话ID
     */
    public void assertChatable(Long sessionId);

    /**
     * 核心问答调度逻辑(流式):从Agent读NDJSON事件边收边转发给前端,
     * 收到done事件时立即写Redis历史并落库对话记录
     * @param chatDTO 问答请求参数
     * @param out 前端响应输出流(NDJSON,一行一个事件)
     */
    public void processChatStream(InterviewChatDTO chatDTO, java.io.OutputStream out);

    /**
     * 结束面试会话
     * @param sessionId 会话ID
     */
    public void endInterview(Long sessionId);

    /**
     * 重新生成某会话的评估报告(覆盖旧报告;LLM失败时保留原报告)
     * @param sessionId 会话ID
     */
    public void regenerateReport(Long sessionId);
}
