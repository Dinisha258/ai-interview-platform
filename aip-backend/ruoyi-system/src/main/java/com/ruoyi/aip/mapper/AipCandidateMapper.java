package com.ruoyi.aip.mapper;

import java.util.List;

import com.ruoyi.common.core.domain.entity.SysUser;

/**
 * 候选人账号Mapper接口
 *
 * @author ruoyi
 */
public interface AipCandidateMapper {

    /** 查询拥有候选人角色的用户列表 */
    List<SysUser> selectCandidateList(SysUser query);

    /** 按角色标识查角色ID */
    Long selectRoleIdByRoleKey(String roleKey);

    /** 查用户的所有角色标识(拦截器判断用) */
    List<String> selectRoleKeysByUserId(Long userId);
}
