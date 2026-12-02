package com.ruoyi.aip.config;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.ruoyi.aip.service.IAipCandidateService;
import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 管理端接口守卫:拦截"纯候选人"账号访问 /aip/manage/** 的请求。
 * 候选人只能走 /api/control(面试流程)与 /api/file(上传),企业管理端仅限企业角色。
 *
 * @author ruoyi
 */
@Component
public class AipManageGuardInterceptor implements HandlerInterceptor {

    @Autowired
    private IAipCandidateService candidateService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Long userId = SecurityUtils.getUserId();
        if (candidateService.isCandidateOnly(userId)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":403,\"msg\":\"候选人账号无权访问企业管理端\"}");
            return false;
        }
        return true;
    }
}
