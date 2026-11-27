import request from '@/utils/request'

// 查询异常记录列表
export function listAlert(query) {
  return request({
    url: '/alert/list',
    method: 'get',
    params: query
  })
}

// 上报弹窗打开时，实时截一帧用于预览（base64，不落库）
export function getAlertSnapshot(examRoomId) {
  return request({
    url: '/alert/snapshot/' + examRoomId,
    method: 'get',
    timeout: 20000
  })
}

// 人工上报异常（提交时把预览的图带回去存证，不传则由后端现截）
export function addAlert(data) {
  return request({
    url: '/alert',
    method: 'post',
    data: data
  })
}

// 标记已处理
export function handleAlert(data) {
  return request({
    url: '/alert/handle',
    method: 'put',
    data: data
  })
}
