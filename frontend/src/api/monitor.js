import request from '@/utils/request'

// 大屏初始化：考场 + 摄像头 + 播放地址 + 当前场次
export function getMonitorGrid() {
  return request({
    url: '/monitor/grid',
    method: 'get'
  })
}

// 3 秒轮询：在线状态、录制状态、实时时长与文件大小、在座人数
export function getMonitorStatus() {
  return request({
    url: '/monitor/status',
    method: 'get'
  })
}

// 总览页：横幅统计 + 最新动态
export function getMonitorOverview() {
  return request({
    url: '/monitor/overview',
    method: 'get'
  })
}

// 顶部统计条
export function getStatOverview() {
  return request({
    url: '/stat/overview',
    method: 'get'
  })
}

// 当前场次
export function getCurrentSession(roomId) {
  return request({
    url: '/session/current/' + roomId,
    method: 'get'
  })
}

// 切换考试阶段
export function changeSessionPhase(id, targetPhase) {
  return request({
    url: '/session/' + id + '/phase',
    method: 'post',
    data: { targetPhase: targetPhase }
  })
}
