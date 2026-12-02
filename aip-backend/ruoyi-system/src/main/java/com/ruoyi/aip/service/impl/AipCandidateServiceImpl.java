package com.ruoyi.aip.service.impl;

import java.util.List;

import com.ruoyi.aip.mapper.AipCandidateMapper;
import com.ruoyi.aip.service.IAipCandidateService;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 候选人账号Service业务层处理
 *
 * @author ruoyi
 */
@Service
public class AipCandidateServiceImpl implements IAipCandidateService {

    /** 候选人角色权限标识 */
    private static final String CANDIDATE_ROLE_KEY = "candidate";

    @Autowired
    private AipCandidateMapper candidateMapper;

    @Autowired
    private ISysUserService userService;

    @Override
    public Long getCandidateRoleId() {
        return candidateMapper.selectRoleIdByRoleKey(CANDIDATE_ROLE_KEY);
    }

    @Override
    public List<SysUser> selectCandidateList(SysUser query) {
        return candidateMapper.selectCandidateList(query);
    }

    @Override
    public int insertCandidate(SysUser user) {
        if (StringUtils.isEmpty(user.getUserName())) {
            throw new ServiceException("账号不能为空");
        }
        if (StringUtils.isEmpty(user.getPassword())) {
            throw new ServiceException("密码不能为空");
        }
        user.setNickName(StringUtils.isNotEmpty(user.getNickName()) ? user.getNickName() : user.getUserName());
        user.setPassword(SecurityUtils.encryptPassword(user.getPassword()));
        user.setStatus("0");
        user.setDelFlag("0");

        if (!userService.checkUserNameUnique(user)) {
            throw new ServiceException("账号 '" + user.getUserName() + "' 已被使用");
        }
        if (!userService.registerUser(user)) {
            throw new ServiceException("创建账号失败");
        }
        Long roleId = getCandidateRoleId();
        if (roleId != null) {
            userService.insertUserAuth(user.getUserId(), new Long[]{roleId});
        }
        return 1;
    }

    @Override
    public int resetPwd(Long userId, String rawPassword) {
        if (StringUtils.isEmpty(rawPassword) || rawPassword.length() < 6) {
            throw new ServiceException("密码至少6位");
        }
        return userService.resetUserPwd(userId, SecurityUtils.encryptPassword(rawPassword));
    }

    @Override
    public int changeStatus(SysUser user) {
        if (user.getUserId() == null || StringUtils.isEmpty(user.getStatus())) {
            throw new ServiceException("参数错误");
        }
        return userService.updateUserStatus(user);
    }

    @Override
    public int deleteCandidates(Long[] userIds) {
        for (Long id : userIds) {
            SysUser dbUser = userService.selectUserById(id);
            if (dbUser != null) {
                // checkUserAllowed 内部会拦截管理员账号(实例方法 isAdmin)
                userService.checkUserAllowed(dbUser);
            }
        }
        return userService.deleteUserByIds(userIds);
    }

    @Override
    public boolean isCandidateOnly(Long userId) {
        // userId=1 是若依超级管理员,永远放行
        if (userId == null || Long.valueOf(1L).equals(userId)) {
            return false;
        }
        List<String> roleKeys = candidateMapper.selectRoleKeysByUserId(userId);
        if (roleKeys == null || roleKeys.isEmpty()) {
            return false;
        }
        // 所有角色都是 candidate → 视为纯候选人,禁止访问管理端
        return roleKeys.stream().allMatch(CANDIDATE_ROLE_KEY::equals);
    }
}
