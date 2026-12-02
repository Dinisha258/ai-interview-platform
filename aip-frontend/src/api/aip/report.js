import request from '@/utils/request'

// 查询综合评估报告列表
export function listReport(query) {
  return request({
    url: '/aip/manage/report/list',
    method: 'get',
    params: query
  })
}

// 查询综合评估报告详细
export function getReport(id) {
  return request({
    url: '/aip/manage/report/' + id,
    method: 'get'
  })
}

// 报告页"面试人"下拉选项:有报告的候选人去重列表(positionId可选)
export function listReportCandidates(positionId) {
  return request({
    url: '/aip/manage/report/candidates',
    method: 'get',
    params: positionId != null ? { positionId } : {}
  })
}

// 重新生成某场面试的报告(覆盖旧报告;LLM耗时长,超时放宽)
export function regenerateReport(sessionId) {
  return request({
    url: '/aip/manage/report/regenerate/' + sessionId,
    method: 'post',
    timeout: 120000
  })
}

// 根据面试场次查询报告(面试结束后前端拉取展示用)
export function getReportBySessionId(sessionId) {
  return request({
    url: '/aip/manage/report/session/' + sessionId,
    method: 'get'
  })
}

// 查询当前候选人自己的全部报告(面试端"我的报告")
export function listMyReports() {
  return request({
    url: '/api/control/myReports',
    method: 'get'
  })
}

// 新增综合评估报告
export function addReport(data) {
  return request({
    url: '/aip/manage/report',
    method: 'post',
    data: data
  })
}

// 修改综合评估报告
export function updateReport(data) {
  return request({
    url: '/aip/manage/report',
    method: 'put',
    data: data
  })
}

// 删除综合评估报告
export function delReport(id) {
  return request({
    url: '/aip/manage/report/' + id,
    method: 'delete'
  })
}
