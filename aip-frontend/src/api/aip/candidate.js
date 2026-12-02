import request from '@/utils/request'

// 查询候选人列表
export function listCandidate(query) {
  return request({
    url: '/aip/manage/candidate/list',
    method: 'get',
    params: query
  })
}

// 新建候选人账号
export function addCandidate(data) {
  return request({
    url: '/aip/manage/candidate',
    method: 'post',
    data: data
  })
}

// 重置候选人密码
export function resetCandidatePwd(data) {
  return request({
    url: '/aip/manage/candidate/resetPwd',
    method: 'put',
    data: data
  })
}

// 启用/停用候选人
export function changeCandidateStatus(data) {
  return request({
    url: '/aip/manage/candidate/changeStatus',
    method: 'put',
    data: data
  })
}

// 删除候选人
export function delCandidate(ids) {
  return request({
    url: '/aip/manage/candidate/' + ids,
    method: 'delete'
  })
}
