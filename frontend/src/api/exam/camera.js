import request from '@/utils/request'

// 查询设备列表
export function listCamera(query) {
  return request({
    url: '/camera/list',
    method: 'get',
    params: query
  })
}

// 查询设备详细
export function getCamera(id) {
  return request({
    url: '/camera/' + id,
    method: 'get'
  })
}

// 新增设备
export function addCamera(data) {
  return request({
    url: '/camera',
    method: 'post',
    data: data
  })
}

// 修改设备
export function updateCamera(data) {
  return request({
    url: '/camera',
    method: 'put',
    data: data
  })
}

// 删除设备
export function delCamera(id) {
  return request({
    url: '/camera/' + id,
    method: 'delete'
  })
}

// 取播放地址
export function getPlayUrl(id) {
  return request({
    url: '/camera/' + id + '/play-url',
    method: 'get'
  })
}
