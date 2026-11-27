<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch">
      <el-form-item label="所属考场" prop="examRoomId">
        <el-select v-model="queryParams.examRoomId" placeholder="全部考场" clearable style="width: 150px">
          <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="异常类型" prop="alertType">
        <el-select v-model="queryParams.alertType" placeholder="全部类型" clearable style="width: 150px">
          <el-option v-for="item in ALERT_TYPES" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="处理状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="全部" clearable style="width: 130px">
          <el-option label="未处理" :value="0" />
          <el-option label="已处理" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="日期">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="-"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 230px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="Plus" @click="handleAdd" v-hasPermi="['alert:add']">上报异常</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="alertList">
      <el-table-column label="发生时间" prop="alertTime" width="165" />
      <el-table-column label="所属考场" width="105">
        <template #default="{ row }">{{ roomCode(row.examRoomId) }}</template>
      </el-table-column>
      <el-table-column label="类型" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="typeTag(row.alertType)" size="small">{{ typeLabel(row.alertType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="危险程度" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.severity" :type="severityTag(row.severity)" size="small" effect="plain">
            {{ severityLabel(row.severity) }}
          </el-tag>
          <span v-else class="no-snap">—</span>
        </template>
      </el-table-column>
      <el-table-column label="描述" prop="description" min-width="200" show-overflow-tooltip />
      <el-table-column label="截图" width="110" align="center">
        <template #default="{ row }">
          <el-image
            v-if="row.snapshotPath"
            :src="'/record' + row.snapshotPath"
            :preview-src-list="['/record' + row.snapshotPath]"
            preview-teleported
            fit="cover"
            style="width: 80px; height: 46px; border-radius: 4px"
          />
          <span v-else class="no-snap">无截图</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.status === 0" type="danger" size="small">未处理</el-tag>
          <el-tag v-else type="success" size="small">已处理</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="处理人" prop="handler" width="110" />
      <el-table-column label="操作" width="110" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            :disabled="row.status === 1"
            @click="handleDoHandle(row)"
            v-hasPermi="['alert:handle']"
          >标记处理</el-button>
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

    <el-dialog v-model="open" title="上报异常" width="520px" append-to-body>
      <el-form ref="alertRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属考场" prop="examRoomId">
          <el-select v-model="form.examRoomId" placeholder="请选择考场" style="width: 100%">
            <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="异常类型" prop="alertType">
          <el-select v-model="form.alertType" placeholder="请选择类型" style="width: 100%">
            <el-option
              v-for="item in MANUAL_TYPES"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="危险程度" prop="severity">
          <el-radio-group v-model="form.severity">
            <el-radio-button
              v-for="item in SEVERITIES"
              :key="item.value"
              :value="item.value"
            >{{ item.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="简单描述一下看到的情况" />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="提交时会自动抓取当前画面存证；设备离线时截图会失败，记录照常写入"
        />
      </el-form>
      <template #footer>
        <el-button @click="open = false">取 消</el-button>
        <el-button type="primary" @click="submitForm">确 定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Alert">
import { ref, reactive, getCurrentInstance, onMounted } from 'vue'
import { listAlert, addAlert, handleAlert } from '@/api/exam/alert'
import { listExamRoom } from '@/api/exam/examRoom'

const { proxy } = getCurrentInstance()

const ALERT_TYPES = [
  { value: 'OFFLINE', label: '设备离线', type: 'info' },
  { value: 'SIGNAL', label: '画面异常', type: 'warning' },
  { value: 'TALK', label: '交头接耳', type: 'danger' },
  { value: 'LEAVE', label: '离座走动', type: 'danger' },
  { value: 'OTHER', label: '其他', type: 'info' }
]

/** 人工只能选这四类，设备离线由系统自动写 */
const MANUAL_TYPES = ALERT_TYPES.filter(item => item.value !== 'OFFLINE')

/** 危险程度三档 */
const SEVERITIES = [
  { value: 'HIGH', label: '高危' },
  { value: 'SUSPECT', label: '疑似' },
  { value: 'LOW', label: '小概率' }
]

const alertList = ref([])
const rooms = ref([])
const dateRange = ref([])
const loading = ref(true)
const showSearch = ref(true)
const total = ref(0)
const open = ref(false)

const data = reactive({
  form: {},
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    examRoomId: undefined,
    alertType: undefined,
    status: undefined
  },
  rules: {
    examRoomId: [{ required: true, message: '请选择所属考场', trigger: 'change' }],
    alertType: [{ required: true, message: '请选择异常类型', trigger: 'change' }],
    severity: [{ required: true, message: '请选择危险程度', trigger: 'change' }]
  }
})

const { form, queryParams, rules } = toRefs(data)

function roomCode(id) {
  const room = rooms.value.find(item => item.id === id)
  return room ? room.roomCode : '-'
}

function typeLabel(value) {
  const item = ALERT_TYPES.find(t => t.value === value)
  return item ? item.label : value || '-'
}

function typeTag(value) {
  const item = ALERT_TYPES.find(t => t.value === value)
  return item ? item.type : 'info'
}

function severityLabel(value) {
  const item = SEVERITIES.find(s => s.value === value)
  return item ? item.label : value
}

function severityTag(value) {
  if (value === 'HIGH') {
    return 'danger'
  }
  return value === 'SUSPECT' ? 'warning' : 'info'
}

function getList() {
  loading.value = true
  const params = { ...queryParams.value }
  if (dateRange.value && dateRange.value.length === 2) {
    params.startDate = dateRange.value[0]
    params.endDate = dateRange.value[1]
  }
  listAlert(params).then(res => {
    alertList.value = res.rows || []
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
  dateRange.value = []
  proxy.resetForm('queryRef')
  handleQuery()
}

function reset() {
  form.value = {
    examRoomId: undefined,
    alertType: undefined,
    severity: undefined,
    description: undefined
  }
  proxy.resetForm('alertRef')
}

function handleAdd() {
  reset()
  open.value = true
}

function submitForm() {
  proxy.$refs['alertRef'].validate(valid => {
    if (!valid) {
      return
    }
    addAlert(form.value).then(() => {
      proxy.$modal.msgSuccess('上报成功')
      open.value = false
      getList()
    })
  })
}

function handleDoHandle(row) {
  proxy.$modal.confirm('确认把这条「' + typeLabel(row.alertType) + '」标记为已处理吗？').then(() => {
    return handleAlert({ id: row.id })
  }).then(() => {
    proxy.$modal.msgSuccess('已标记处理')
    getList()
  }).catch(() => {})
}

onMounted(() => {
  loadRooms()
  getList()
})
</script>

<style scoped>
.no-snap {
  color: #b0bcc9;
  font-size: 12px;
}
</style>
