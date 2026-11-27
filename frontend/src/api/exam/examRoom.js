import request from '@/utils/request'

// 查询考场列表
export function listExamRoom(query) {
  return request({
    url: '/exam/room/list',
    method: 'get',
    params: query
  })
}

// 查询考场详细
export function getExamRoom(id) {
  return request({
    url: '/exam/room/' + id,
    method: 'get'
  })
}

// 新增考场
export function addExamRoom(data) {
  return request({
    url: '/exam/room',
    method: 'post',
    data: data
  })
}

// 修改考场
export function updateExamRoom(data) {
  return request({
    url: '/exam/room',
    method: 'put',
    data: data
  })
}

// 删除考场
export function delExamRoom(id) {
  return request({
    url: '/exam/room/' + id,
    method: 'delete'
  })
}
