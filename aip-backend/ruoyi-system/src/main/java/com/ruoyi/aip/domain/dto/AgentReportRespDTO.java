package com.ruoyi.aip.domain.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 报告生成响应DTO —— Agent 返回的结构化报告数据
 */
@Data
public class AgentReportRespDTO {
    private BigDecimal totalScore;       // 综合得分 0-100
    private String radarDimensions;      // 雷达图JSON: {"专业知识":85, ...}
    private String highlights;           // 面试亮点
    private String weaknesses;           // 核心薄弱点
    private String learningAdvice;       // 学习建议
}
