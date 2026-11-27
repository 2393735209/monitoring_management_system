import request from '@/utils/request'

// 查询考试场次列表
export function listSession(query) {
  return request({
    url: '/session/list',
    method: 'get',
    params: query
  })
}

// 查询场次详细
export function getSession(id) {
  return request({
    url: '/session/' + id,
    method: 'get'
  })
}

// 新增场次
export function addSession(data) {
  return request({
    url: '/session',
    method: 'post',
    data: data
  })
}

// 修改场次
export function updateSession(data) {
  return request({
    url: '/session',
    method: 'put',
    data: data
  })
}

// 删除场次
export function delSession(id) {
  return request({
    url: '/session/' + id,
    method: 'delete'
  })
}

// 切换考试阶段（只能相邻切换）
export function changePhase(id, targetPhase) {
  return request({
    url: '/session/' + id + '/phase',
    method: 'post',
    data: { targetPhase: targetPhase }
  })
}
