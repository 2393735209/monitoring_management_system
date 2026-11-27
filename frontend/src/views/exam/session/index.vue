<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch">
      <el-form-item label="所属考场" prop="examRoomId">
        <el-select v-model="queryParams.examRoomId" placeholder="全部考场" clearable style="width: 180px">
          <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="考试阶段" prop="phase">
        <el-select v-model="queryParams.phase" placeholder="全部阶段" clearable style="width: 150px">
          <el-option v-for="item in PHASES" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="Plus" @click="handleAdd" v-hasPermi="['session:add']">新增场次</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="sessionList">
      <el-table-column label="所属考场" width="110">
        <template #default="{ row }">{{ roomCode(row.examRoomId) }}</template>
      </el-table-column>
      <el-table-column label="考试名称" prop="name" min-width="180" show-overflow-tooltip />
      <el-table-column label="考试科目" prop="subject" min-width="130" show-overflow-tooltip />
      <el-table-column label="考试阶段" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="phaseType(row.phase)" size="small">{{ phaseLabel(row.phase) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="计划开始" prop="planStart" width="165" />
      <el-table-column label="计划结束" prop="planEnd" width="165" />
      <el-table-column label="阶段变更时间" prop="phaseChangeTime" width="165" />
      <el-table-column label="操作" width="220" align="center" fixed="right">
        <template #default="{ row }">
          <el-dropdown
            v-if="adjacentPhases(row.phase).length"
            style="margin-right: 8px"
            @command="cmd => handlePhase(row, cmd)"
          >
            <el-button link type="warning" v-hasPermi="['session:edit']">
              切换阶段<el-icon style="margin-left: 2px"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="item in adjacentPhases(row.phase)"
                  :key="item.value"
                  :command="item.value"
                >
                  切换到「{{ item.label }}」
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button link type="primary" @click="handleEdit(row)" v-hasPermi="['session:edit']">修改</el-button>
          <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['session:remove']">删除</el-button>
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
      <el-form ref="sessionRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属考场" prop="examRoomId">
          <el-select v-model="form.examRoomId" placeholder="请选择考场" style="width: 100%" :disabled="!!form.id">
            <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="考试名称" prop="name">
          <el-input v-model="form.name" placeholder="如 2026年秋季期末考试" />
        </el-form-item>
        <el-form-item label="考试科目" prop="subject">
          <el-input v-model="form.subject" placeholder="如 高等数学" />
        </el-form-item>
        <el-form-item label="计划开始" prop="planStart">
          <el-date-picker
            v-model="form.planStart"
            type="datetime"
            placeholder="选择开始时间"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="计划结束" prop="planEnd">
          <el-date-picker
            v-model="form.planEnd"
            type="datetime"
            placeholder="选择结束时间"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="新增后默认「待考」，用列表里的「切换阶段」按 待考 → 发卷 → 考试中 → 收卷 → 结束 逐级切换，不能跨级"
        />
      </el-form>
      <template #footer>
        <el-button @click="open = false">取 消</el-button>
        <el-button type="primary" @click="submitForm">确 定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="ExamSession">
import { ref, reactive, getCurrentInstance, onMounted } from 'vue'
import { listSession, getSession, addSession, updateSession, delSession, changePhase } from '@/api/exam/session'
import { listExamRoom } from '@/api/exam/examRoom'

const { proxy } = getCurrentInstance()

/** 阶段顺序固定，切换只允许相邻 */
const PHASES = [
  { value: 'PENDING', label: '待考', type: 'info' },
  { value: 'DISTRIBUTING', label: '发卷', type: 'warning' },
  { value: 'IN_PROGRESS', label: '考试中', type: 'success' },
  { value: 'COLLECTING', label: '收卷', type: 'warning' },
  { value: 'FINISHED', label: '已结束', type: 'info' }
]

const sessionList = ref([])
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
    examRoomId: undefined,
    phase: undefined
  },
  rules: {
    examRoomId: [{ required: true, message: '请选择所属考场', trigger: 'change' }],
    name: [{ required: true, message: '考试名称不能为空', trigger: 'blur' }],
    subject: [{ required: true, message: '考试科目不能为空', trigger: 'blur' }]
  }
})

const { queryParams, form, rules } = toRefs(data)

function roomCode(id) {
  const room = rooms.value.find(item => item.id === id)
  return room ? room.roomCode : '-'
}

function phaseLabel(value) {
  const item = PHASES.find(p => p.value === value)
  return item ? item.label : value || '-'
}

function phaseType(value) {
  const item = PHASES.find(p => p.value === value)
  return item ? item.type : 'info'
}

/** 只返回前后相邻的阶段，供下拉使用；已结束是终态，不再给切换入口 */
function adjacentPhases(current) {
  if (current === 'FINISHED') {
    return []
  }
  const index = PHASES.findIndex(p => p.value === current)
  if (index < 0) {
    return []
  }
  const list = []
  if (index > 0) {
    list.push(PHASES[index - 1])
  }
  if (index < PHASES.length - 1) {
    list.push(PHASES[index + 1])
  }
  return list
}

function getList() {
  loading.value = true
  listSession(queryParams.value).then(res => {
    sessionList.value = res.rows || []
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
    name: undefined,
    subject: undefined,
    planStart: undefined,
    planEnd: undefined
  }
  proxy.resetForm('sessionRef')
}

function handleAdd() {
  reset()
  open.value = true
  title.value = '新增考试场次'
}

function handleEdit(row) {
  reset()
  getSession(row.id).then(res => {
    form.value = res.data
    open.value = true
    title.value = '修改考试场次'
  })
}

function submitForm() {
  proxy.$refs['sessionRef'].validate(valid => {
    if (!valid) {
      return
    }
    const action = form.value.id ? updateSession(form.value) : addSession(form.value)
    action.then(() => {
      proxy.$modal.msgSuccess(form.value.id ? '修改成功' : '新增成功')
      open.value = false
      getList()
    })
  })
}

function handlePhase(row, targetPhase) {
  const label = phaseLabel(targetPhase)
  proxy.$modal.confirm('确认把「' + row.subject + '」切换到「' + label + '」吗？').then(() => {
    return changePhase(row.id, targetPhase)
  }).then(() => {
    proxy.$modal.msgSuccess('已切换到' + label)
    getList()
  }).catch(() => {})
}

function handleDelete(row) {
  proxy.$modal.confirm('确认删除场次「' + (row.subject || '') + '」吗？').then(() => {
    return delSession(row.id)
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
