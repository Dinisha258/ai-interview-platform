package com.ruoyi.aip.controller.manage;

import java.util.List;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.aip.domain.AipInterviewReport;
import com.ruoyi.aip.service.IAipInterviewReportService;
import com.ruoyi.aip.service.IAipInterviewSessionService;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.core.page.TableDataInfo;

/**
 * 综合评估报告Controller
 *
 * @author ruoyi
 * @date 2026-03-31
 */
@RestController
@RequestMapping("/aip/manage/report")
public class AipInterviewReportController extends BaseController
{
    @Autowired
    private IAipInterviewReportService aipInterviewReportService;

    @Autowired
    private IAipInterviewSessionService aipInterviewSessionService;

    /**
     * 重新生成某场面试的评估报告(覆盖旧报告;生成失败时原报告保留)
     * 仅企业端可用(候选人访问会被权限守卫拦截,防止刷分)
     */
    @Log(title = "综合评估报告", businessType = BusinessType.UPDATE)
    @PostMapping("/regenerate/{sessionId}")
    public AjaxResult regenerate(@PathVariable("sessionId") Long sessionId)
    {
        aipInterviewSessionService.regenerateReport(sessionId);
        return success("报告已重新生成");
    }

    /**
     * 查询综合评估报告列表
     */
    @GetMapping("/list")
    public TableDataInfo list(AipInterviewReport aipInterviewReport)
    {
        startPage();
        List<AipInterviewReport> list = aipInterviewReportService.selectAipInterviewReportList(aipInterviewReport);
        return getDataTable(list);
    }

    /**
     * 报告页"面试人"下拉选项:有报告的候选人去重列表(positionId可选)
     */
    @GetMapping("/candidates")
    public AjaxResult candidates(Long positionId)
    {
        return success(aipInterviewReportService.selectReportUsers(positionId));
    }

    /**
     * 根据面试场次查询报告(面试结束后前端拉取展示用)
     */
    @GetMapping("/session/{sessionId}")
    public AjaxResult getBySessionId(@PathVariable("sessionId") Long sessionId)
    {
        return success(aipInterviewReportService.selectAipInterviewReportBySessionId(sessionId));
    }

    /**
     * 导出综合评估报告列表
     */
    @Log(title = "综合评估报告", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, AipInterviewReport aipInterviewReport)
    {
        List<AipInterviewReport> list = aipInterviewReportService.selectAipInterviewReportList(aipInterviewReport);
        ExcelUtil<AipInterviewReport> util = new ExcelUtil<AipInterviewReport>(AipInterviewReport.class);
        util.exportExcel(response, list, "综合评估报告数据");
    }

    /**
     * 获取综合评估报告详细信息
     */
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(aipInterviewReportService.selectAipInterviewReportById(id));
    }

    /**
     * 新增综合评估报告
     */
    @Log(title = "综合评估报告", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody AipInterviewReport aipInterviewReport)
    {
        return toAjax(aipInterviewReportService.insertAipInterviewReport(aipInterviewReport));
    }

    /**
     * 修改综合评估报告
     */
    @Log(title = "综合评估报告", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody AipInterviewReport aipInterviewReport)
    {
        return toAjax(aipInterviewReportService.updateAipInterviewReport(aipInterviewReport));
    }

    /**
     * 删除综合评估报告
     */
    @Log(title = "综合评估报告", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(aipInterviewReportService.deleteAipInterviewReportByIds(ids));
    }
}
