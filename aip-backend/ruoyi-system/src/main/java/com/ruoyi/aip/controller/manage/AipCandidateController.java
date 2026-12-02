package com.ruoyi.aip.controller.manage;

import java.util.List;

import com.ruoyi.aip.service.IAipCandidateService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 候选人账号管理Controller(企业端)
 *
 * @author ruoyi
 */
@RestController
@RequestMapping("/aip/manage/candidate")
public class AipCandidateController extends BaseController {

    @Autowired
    private IAipCandidateService candidateService;

    /**
     * 查询候选人列表
     */
    @GetMapping("/list")
    public TableDataInfo list(SysUser query) {
        startPage();
        List<SysUser> list = candidateService.selectCandidateList(query);
        return getDataTable(list);
    }

    /**
     * 新建候选人账号(自动赋予候选人角色)
     */
    @Log(title = "候选人管理", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SysUser user) {
        return toAjax(candidateService.insertCandidate(user));
    }

    /**
     * 重置候选人密码
     */
    @Log(title = "候选人管理", businessType = BusinessType.UPDATE)
    @PutMapping("/resetPwd")
    public AjaxResult resetPwd(@RequestBody SysUser user) {
        if (user.getUserId() == null) {
            return error("参数错误");
        }
        return toAjax(candidateService.resetPwd(user.getUserId(), user.getPassword()));
    }

    /**
     * 启用/停用候选人
     */
    @Log(title = "候选人管理", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysUser user) {
        return toAjax(candidateService.changeStatus(user));
    }

    /**
     * 删除候选人
     */
    @Log(title = "候选人管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(candidateService.deleteCandidates(ids));
    }
}
