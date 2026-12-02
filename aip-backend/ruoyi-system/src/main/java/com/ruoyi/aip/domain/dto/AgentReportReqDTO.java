package com.ruoyi.aip.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 报告生成请求DTO —— 结束面试时打包整场对话记录发给 Agent
 */
@Data
public class AgentReportReqDTO {
    private Long sessionId;
    private String positionName;     // 岗位名
    private Integer targetLevel;     // 目标等级
    private List<ChatMessageDTO> dialogues; // 整场对话记录
    private List<AgentChatReqDTO.QuestionDTO> questions; // 岗位题库(报告打分参考)
    private String voiceFeatures; // 整场语音特征聚合(各轮摘要拼接,可能为空)

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ChatMessageDTO {
        private String role;    // user / ai
        private String content;
    }
}
