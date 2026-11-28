package com.ruoyi.aip.controller.control;

import java.util.List;

import com.ruoyi.aip.domain.AipInterviewDialogue;
import com.ruoyi.aip.domain.AipInterviewSession;
import com.ruoyi.aip.domain.AipPosition;
import com.ruoyi.aip.domain.dto.InterviewChatDTO;
import com.ruoyi.aip.service.IAipInterviewDialogueService;
import com.ruoyi.aip.service.IAipInterviewReportService;
import com.ruoyi.aip.service.IAipInterviewSessionService;
import com.ruoyi.aip.service.IAipPositionService;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.aip.domain.dto.StartInterviewDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/control")
public class AipInterviewController extends BaseController {

    @Autowired
    private IAipInterviewSessionService iAipInterviewSessionService;

    @Autowired
    private IAipInterviewDialogueService iAipInterviewDialogueService;

    @Autowired
    private IAipInterviewReportService iAipInterviewReportService;

    @Autowired
    private IAipPositionService iAipPositionService;

    /**
     * 开始/创建面试会话
     */
    @PostMapping("/start")
    public AjaxResult start(@Validated @RequestBody StartInterviewDTO startDTO) {
        Long userId = SecurityUtils.getUserId();
        Long sessionId = iAipInterviewSessionService.startInterview(userId, startDTO);
        return AjaxResult.success("会话创建成功", sessionId);
    }

    /**
     * 面试核心问答接口(NDJSON流式):接收学生回答,AI追问边生成边返回。
     * 事件序列: delta* → done(元数据) → tts(可选),或 error。
     * 校验失败(会话无效/无权)在流开始前抛出,走全局异常处理器返回普通JSON。
     */
    @PostMapping("/chat")
    public ResponseEntity<StreamingResponseBody> chat(@Validated @RequestBody InterviewChatDTO chatDTO) {
        iAipInterviewSessionService.assertChatable(chatDTO.getSessionId());
        StreamingResponseBody body = out -> iAipInterviewSessionService.processChatStream(chatDTO, out);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-ndjson;charset=UTF-8"))
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    /**
     * 结束面试会话
     */
    @PostMapping("/end/{sessionId}")
    public AjaxResult end(@PathVariable Long sessionId) {
        iAipInterviewSessionService.endInterview(sessionId);
        return AjaxResult.success("面试已结束");
    }

    /**
     * 获取当前用户的面试会话列表（含岗位名称）
     */
    @GetMapping("/sessions")
    public AjaxResult sessions() {
        Long userId = SecurityUtils.getUserId();
        AipInterviewSession query = new AipInterviewSession();
        query.setUserId(userId);
        List<AipInterviewSession> list = iAipInterviewSessionService.selectAipInterviewSessionList(query);
        return AjaxResult.success(list);
    }

    /**
     * 获取指定会话的对话记录(仅限本人的会话:会话ID自增可遍历,防越权看他人面试内容)
     */
    @GetMapping("/dialogues/{sessionId}")
    public AjaxResult dialogues(@PathVariable Long sessionId) {
        AipInterviewSession session = iAipInterviewSessionService.selectAipInterviewSessionById(sessionId);
        Long userId = SecurityUtils.getUserId();
        if (session == null || session.getUserId() == null || !session.getUserId().equals(userId)) {
            throw new ServiceException("会话不存在或无权访问");
        }
        AipInterviewDialogue query = new AipInterviewDialogue();
        query.setSessionId(sessionId);
        List<AipInterviewDialogue> list = iAipInterviewDialogueService.selectAipInterviewDialogueList(query);
        return AjaxResult.success(list);
    }

    /**
     * 获取当前候选人自己的全部面试报告(面试端"我的报告")
     */
    @GetMapping("/myReports")
    public AjaxResult myReports() {
        Long userId = SecurityUtils.getUserId();
        return AjaxResult.success(iAipInterviewReportService.selectMyReportList(userId));
    }

    /**
     * 面试端拉取可选岗位(仅启用中的,给"新面试"弹窗下拉用;候选人无权访问管理端接口)
     */
    @GetMapping("/positions")
    public AjaxResult positions() {
        AipPosition query = new AipPosition();
        java.util.List<AipPosition> all = iAipPositionService.selectAipPositionList(query);
        java.util.List<AipPosition> active = new java.util.ArrayList<>();
        if (all != null) {
            for (AipPosition p : all) {
                if (p.getStatus() == null || p.getStatus() == 0) {
                    active.add(p);
                }
            }
        }
        return AjaxResult.success(active);
    }
}
