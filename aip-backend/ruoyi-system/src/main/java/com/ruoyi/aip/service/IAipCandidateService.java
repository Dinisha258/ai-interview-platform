package com.ruoyi.aip.service;

import java.util.List;

import com.ruoyi.common.core.domain.entity.SysUser;

/**
 * 候选人账号Service接口(面试端账号体系)
 *
 * @author ruoyi
 */
public interface IAipCandidateService {

    /** 查"候选人"角色ID(role_key=candidate),不存在返回null */
    Long getCandidateRoleId();

    /** 查询候选人列表(仅含拥有候选人角色的用户) */
    List<SysUser> selectCandidateList(SysUser query);

    /** 新建候选人账号(自动加密密码+赋予候选人角色),账号重复抛ServiceException */
    int insertCandidate(SysUser user);

    /** 重置候选人密码 */
    int resetPwd(Long userId, String rawPassword);

    /** 启用/停用候选人 */
    int changeStatus(SysUser user);

    /** 删除候选人(连带删除用户角色关联) */
    int deleteCandidates(Long[] userIds);

    /** 判断用户是否"仅有候选人角色"(用于拦截其访问管理端接口) */
    boolean isCandidateOnly(Long userId);
}
