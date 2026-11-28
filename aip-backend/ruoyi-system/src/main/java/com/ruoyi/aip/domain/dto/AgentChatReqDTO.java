package com.ruoyi.aip.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
public class AgentChatReqDTO {
    private Long sessionId;
    private String currentInput;     // 学生本次回答（纯文本输入）
    private String audioUrl;         // 录音文件在 MinIO 上的 URL
    private String positionName;     // 岗位名
    private Integer targetLevel;     // 难度等级
    private Long positionId;         // 岗位ID(RAG按岗位检索知识库)
    private List<ChatMessageDTO> history; // Redis 历史记录
    private List<QuestionDTO> questions; // 该岗位题库(出题与打分参考)
    private Boolean stream;              // true=Agent以NDJSON流式返回(delta/done/tts/error)

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ChatMessageDTO {
        private String role;
        private String content;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class QuestionDTO {
        private String type;      // 题目分类
        private Long difficulty;  // 难度系数
        private String content;   // 题目内容
        private String answer;    // 标准参考答案
    }
}
