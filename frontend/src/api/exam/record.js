import request from '@/utils/request'

// 查询归档录像列表
export function listRecord(query) {
  return request({
    url: '/record/list',
    method: 'get',
    params: query
  })
}

// 按考试场次分组的归档数据（一场考试可能覆盖多个考场）
export function getRecordGrouped() {
  return request({
    url: '/record/grouped',
    method: 'get'
  })
}

// 查询录像详细
export function getRecord(id) {
  return request({
    url: '/record/' + id,
    method: 'get'
  })
}

// 删除录像（同时删磁盘文件）
export function delRecord(id) {
  return request({
    url: '/record/' + id,
    method: 'delete'
  })
}

// 取播放地址（返回 /record/yyyy/MM/dd/考场/xxx.mp4）
export function getPlayUrl(id) {
  return request({
    url: '/record/' + id + '/play-url',
    method: 'get'
  })
}

// 开始录制
export function startRecord(cameraId) {
  return request({
    url: '/record/start',
    method: 'post',
    data: { cameraId: cameraId }
  })
}

// 停止录制（后端会等封口、搬运、生成缩略图）
export function stopRecord(cameraId) {
  return request({
    url: '/record/stop',
    method: 'post',
    data: { cameraId: cameraId }
  })
}
