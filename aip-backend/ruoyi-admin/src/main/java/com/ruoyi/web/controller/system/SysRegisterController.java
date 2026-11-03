package com.ruoyi.web.controller.system;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.aip.service.IAipCandidateService;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.RegisterBody;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.framework.web.service.SysRegisterService;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.system.service.ISysUserService;

/**
 * 注册验证
 * AIP扩展:注册成功后自动赋予"候选人"角色(面试端账号)
 *
 * @author ruoyi
 */
@RestController
public class SysRegisterController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(SysRegisterController.class);

    @Autowired
    private SysRegisterService registerService;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    private ISysUserService userService;

    @Autowired
    private IAipCandidateService candidateService;

    @PostMapping("/register")
    public AjaxResult register(@RequestBody RegisterBody user)
    {
        if (!("true".equals(configService.selectConfigByKey("sys.account.registerUser"))))
        {
            return error("当前系统没有开启注册功能！");
        }
        String msg = registerService.register(user);
        if (StringUtils.isNotEmpty(msg))
        {
            return error(msg);
        }

        // 注册成功 → 自动赋予"候选人"角色(失败不影响注册结果)
        try
        {
            SysUser newUser = userService.selectUserByUserName(user.getUsername());
            Long candidateRoleId = candidateService.getCandidateRoleId();
            if (newUser != null && candidateRoleId != null)
            {
                userService.insertUserAuth(newUser.getUserId(), new Long[]{candidateRoleId});
            }
        }
        catch (Exception e)
        {
            log.warn("注册用户{}赋予候选人角色失败: {}", user.getUsername(), e.getMessage());
        }
        return success();
    }
}
