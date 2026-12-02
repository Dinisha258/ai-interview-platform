package com.ruoyi.aip.service;

import java.util.List;
import java.util.Map;
import com.ruoyi.aip.domain.AipInterviewReport;

/**
 * 综合评估报告Service接口
 * 
 * @author ruoyi
 * @date 2026-03-31
 */
public interface IAipInterviewReportService 
{
    /**
     * 查询综合评估报告
     * 
     * @param id 综合评估报告主键
     * @return 综合评估报告
     */
    public AipInterviewReport selectAipInterviewReportById(Long id);

    /**
     * 查询综合评估报告列表
     * 
     * @param aipInterviewReport 综合评估报告
     * @return 综合评估报告集合
     */
    public List<AipInterviewReport> selectAipInterviewReportList(AipInterviewReport aipInterviewReport);

    /**
     * 有报告的候选人去重列表(报告页"面试人"下拉选项)
     *
     * @param positionId 岗位ID(可选,为空查全部)
     * @return userId/nickName/userName 集合
     */
    public List<Map<String, Object>> selectReportUsers(Long positionId);

    /**
     * 根据面试场次ID查询报告(面试结束后前端拉取展示用)
     *
     * @param sessionId 面试场次ID
     * @return 综合评估报告
     */
    public AipInterviewReport selectAipInterviewReportBySessionId(Long sessionId);

    /**
     * 查询某候选人自己的全部报告(面试端"我的报告"用)
     *
     * @param userId 候选人用户ID
     * @return 报告集合
     */
    public List<AipInterviewReport> selectMyReportList(Long userId);

    /**
     * 新增综合评估报告
     * 
     * @param aipInterviewReport 综合评估报告
     * @return 结果
     */
    public int insertAipInterviewReport(AipInterviewReport aipInterviewReport);

    /**
     * 修改综合评估报告
     * 
     * @param aipInterviewReport 综合评估报告
     * @return 结果
     */
    public int updateAipInterviewReport(AipInterviewReport aipInterviewReport);

    /**
     * 批量删除综合评估报告
     * 
     * @param ids 需要删除的综合评估报告主键集合
     * @return 结果
     */
    public int deleteAipInterviewReportByIds(Long[] ids);

    /**
     * 删除综合评估报告信息
     * 
     * @param id 综合评估报告主键
     * @return 结果
     */
    public int deleteAipInterviewReportById(Long id);
}
