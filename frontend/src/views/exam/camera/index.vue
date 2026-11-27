<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch">
      <el-form-item label="设备名称" prop="deviceName">
        <el-input
          v-model="queryParams.deviceName"
          placeholder="请输入设备名称"
          clearable
          style="width: 180px"
          @keyup.enter="handleQuery"
        />
      </el-form-item>
      <el-form-item label="所属考场" prop="examRoomId">
        <el-select v-model="queryParams.examRoomId" placeholder="全部考场" clearable style="width: 180px">
          <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="在线状态" prop="onlineStatus">
        <el-select v-model="queryParams.onlineStatus" placeholder="全部" clearable style="width: 120px">
          <el-option label="在线" :value="1" />
          <el-option label="离线" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="Plus" @click="handleAdd" v-hasPermi="['camera:add']">新增设备</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="cameraList">
      <el-table-column label="设备名称" prop="deviceName" min-width="150" show-overflow-tooltip />
      <el-table-column label="所属考场" width="110">
        <template #default="{ row }">{{ roomCode(row.examRoomId) }}</template>
      </el-table-column>
      <el-table-column label="流名" prop="streamId" width="110" />
      <el-table-column label="视频源" prop="rtspUrl" min-width="240" show-overflow-tooltip />
      <el-table-column label="在线状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.onlineStatus === 1 ? 'success' : 'info'" size="small">
            {{ row.onlineStatus === 1 ? '在线' : '离线' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="接入方式" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="row.proxyKey ? 'warning' : ''" size="small" effect="plain">
            {{ row.proxyKey ? '拉流代理' : '外部直推' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" prop="createTime" width="165" />
      <el-table-column label="操作" width="130" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleEdit(row)" v-hasPermi="['camera:edit']">修改</el-button>
          <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['camera:remove']">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      v-model:page="queryParams.pageNum"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog v-model="open" :title="title" width="560px" append-to-body>
      <el-form ref="cameraRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属考场" prop="examRoomId">
          <el-select v-model="form.examRoomId" placeholder="请选择考场" style="width: 100%">
            <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="设备名称" prop="deviceName">
          <el-input v-model="form.deviceName" placeholder="如 A101主摄像头" />
        </el-form-item>
        <el-form-item label="流名" prop="streamId">
          <el-input v-model="form.streamId" placeholder="如 cam1，全局唯一" :disabled="!!form.id" />
        </el-form-item>
        <el-form-item label="视频源" prop="rtspUrl">
          <el-input v-model="form.rtspUrl" placeholder="如 rtsp://127.0.0.1:554/live/cam1" />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="流名已在 ZLMediaKit 里存在时只登记不拉流；不存在时后端会用视频源地址自动拉流"
        />
      </el-form>
      <template #footer>
        <el-button @click="open = false">取 消</el-button>
        <el-button type="primary" @click="submitForm">确 定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Camera">
import { ref, reactive, getCurrentInstance, onMounted } from 'vue'
import { listCamera, getCamera, addCamera, updateCamera, delCamera } from '@/api/exam/camera'
import { listExamRoom } from '@/api/exam/examRoom'

const { proxy } = getCurrentInstance()

const cameraList = ref([])
const rooms = ref([])
const open = ref(false)
const loading = ref(true)
const showSearch = ref(true)
const total = ref(0)
const title = ref('')

const data = reactive({
  form: {},
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    deviceName: undefined,
    examRoomId: undefined,
    onlineStatus: undefined
  },
  rules: {
    examRoomId: [{ required: true, message: '请选择所属考场', trigger: 'change' }],
    deviceName: [{ required: true, message: '设备名称不能为空', trigger: 'blur' }],
    streamId: [{ required: true, message: '流名不能为空', trigger: 'blur' }],
    rtspUrl: [{ required: true, message: '视频源不能为空', trigger: 'blur' }]
  }
})

const { queryParams, form, rules } = toRefs(data)

function roomCode(id) {
  const room = rooms.value.find(item => item.id === id)
  return room ? room.roomCode : '-'
}

function getList() {
  loading.value = true
  listCamera(queryParams.value).then(res => {
    cameraList.value = res.rows || []
    total.value = res.total || 0
    loading.value = false
  }).catch(() => {
    loading.value = false
  })
}

function loadRooms() {
  listExamRoom({ pageNum: 1, pageSize: 999 }).then(res => {
    rooms.value = res.rows || []
  })
}

function handleQuery() {
  queryParams.value.pageNum = 1
  getList()
}

function resetQuery() {
  proxy.resetForm('queryRef')
  handleQuery()
}

function reset() {
  form.value = {
    id: undefined,
    examRoomId: undefined,
    deviceName: undefined,
    streamId: undefined,
    rtspUrl: undefined
  }
  proxy.resetForm('cameraRef')
}

function handleAdd() {
  reset()
  open.value = true
  title.value = '新增设备'
}

function handleEdit(row) {
  reset()
  getCamera(row.id).then(res => {
    form.value = res.data
    open.value = true
    title.value = '修改设备'
  })
}

function submitForm() {
  proxy.$refs['cameraRef'].validate(valid => {
    if (!valid) {
      return
    }
    const action = form.value.id ? updateCamera(form.value) : addCamera(form.value)
    action.then(() => {
      proxy.$modal.msgSuccess(form.value.id ? '修改成功' : '新增成功')
      open.value = false
      getList()
    })
  })
}

function handleDelete(row) {
  proxy.$modal.confirm('确认删除设备「' + row.deviceName + '」吗？正在录制时会被拒绝。').then(() => {
    return delCamera(row.id)
  }).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    getList()
  }).catch(() => {})
}

onMounted(() => {
  loadRooms()
  getList()
})
</script>
