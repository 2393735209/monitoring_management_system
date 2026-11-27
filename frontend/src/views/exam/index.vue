<template>
  <div class="app-container">
    <el-row :gutter="12">
      <!-- 左侧：楼栋 → 教室 → 考场 三级结构 -->
      <el-col :span="6">
        <el-card shadow="never">
          <template #header>
            <div class="tree-header">
              <span>考场结构</span>
              <el-button link type="primary" icon="Refresh" @click="loadAll">刷新</el-button>
            </div>
          </template>
          <el-tree
            v-loading="loading"
            :data="treeData"
            :props="{ label: 'label', children: 'children' }"
            node-key="key"
            default-expand-all
            highlight-current
            :expand-on-click-node="false"
            @node-click="handleNodeClick"
          >
            <template #default="{ data }">
              <span class="node-label">
                {{ data.label }}
                <el-tag v-if="data.level === 1" size="small" type="info">楼栋</el-tag>
                <el-tag v-else-if="data.level === 2" size="small" type="success">教室</el-tag>
                <el-tag v-else size="small" type="warning">考场</el-tag>
              </span>
            </template>
          </el-tree>
          <el-empty v-if="!treeData.length" description="还没有数据，先在右侧新增楼栋" :image-size="70" />
        </el-card>
      </el-col>

      <!-- 右侧：三个层级的表格 -->
      <el-col :span="18">
        <el-card shadow="never">
          <el-tabs v-model="activeTab">
            <!-- 楼栋 -->
            <el-tab-pane label="楼栋" name="building">
              <el-row :gutter="10" class="mb8">
                <el-col :span="1.5">
                  <el-button type="primary" plain icon="Plus" @click="handleAddBuilding" v-hasPermi="['exam:building:add']">新增楼栋</el-button>
                </el-col>
              </el-row>
              <el-table :data="buildings" v-loading="loading">
                <el-table-column label="楼栋名称" prop="name" min-width="140" />
                <el-table-column label="校区" prop="campus" min-width="120" />
                <el-table-column label="备注" prop="remark" min-width="140" show-overflow-tooltip />
                <el-table-column label="创建时间" prop="createTime" width="170" />
                <el-table-column label="操作" width="140" align="center">
                  <template #default="{ row }">
                    <el-button link type="primary" @click="handleEditBuilding(row)" v-hasPermi="['exam:building:edit']">修改</el-button>
                    <el-button link type="danger" @click="handleDelBuilding(row)" v-hasPermi="['exam:building:remove']">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>

            <!-- 教室 -->
            <el-tab-pane label="教室" name="classroom">
              <el-form :inline="true" class="mb8">
                <el-form-item label="所属楼栋">
                  <el-select v-model="classroomFilter.buildingId" placeholder="全部楼栋" clearable style="width: 180px">
                    <el-option v-for="b in buildings" :key="b.id" :label="b.name" :value="b.id" />
                  </el-select>
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" plain icon="Plus" @click="handleAddClassroom" v-hasPermi="['exam:classroom:add']">新增教室</el-button>
                </el-form-item>
              </el-form>
              <el-table :data="classroomTable" v-loading="loading">
                <el-table-column label="所属楼栋" width="140">
                  <template #default="{ row }">{{ buildingName(row.buildingId) }}</template>
                </el-table-column>
                <el-table-column label="房间号" prop="roomNo" width="120" />
                <el-table-column label="楼层" prop="floor" width="80" />
                <el-table-column label="座位数" prop="capacity" width="90" />
                <el-table-column label="创建时间" prop="createTime" width="170" />
                <el-table-column label="操作" width="140" align="center">
                  <template #default="{ row }">
                    <el-button link type="primary" @click="handleEditClassroom(row)" v-hasPermi="['exam:classroom:edit']">修改</el-button>
                    <el-button link type="danger" @click="handleDelClassroom(row)" v-hasPermi="['exam:classroom:remove']">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>

            <!-- 考场 -->
            <el-tab-pane label="考场" name="examroom">
              <el-form :inline="true" class="mb8">
                <el-form-item label="所属教室">
                  <el-select v-model="examRoomFilter.classroomId" placeholder="全部教室" clearable style="width: 200px">
                    <el-option v-for="c in classrooms" :key="c.id" :label="classroomLabel(c.id)" :value="c.id" />
                  </el-select>
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" plain icon="Plus" @click="handleAddExamRoom" v-hasPermi="['exam:room:add']">新增考场</el-button>
                </el-form-item>
              </el-form>
              <el-table :data="examRoomTable" v-loading="loading">
                <el-table-column label="考场编号" prop="roomCode" width="120" />
                <el-table-column label="所属教室" min-width="140">
                  <template #default="{ row }">{{ classroomLabel(row.classroomId) }}</template>
                </el-table-column>
                <el-table-column label="座位数" prop="seatCount" width="90" />
                <el-table-column label="状态" width="90">
                  <template #default="{ row }">
                    <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="创建时间" prop="createTime" width="170" />
                <el-table-column label="操作" width="140" align="center">
                  <template #default="{ row }">
                    <el-button link type="primary" @click="handleEditExamRoom(row)" v-hasPermi="['exam:room:edit']">修改</el-button>
                    <el-button link type="danger" @click="handleDelExamRoom(row)" v-hasPermi="['exam:room:remove']">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>
          </el-tabs>
        </el-card>
      </el-col>
    </el-row>

    <!-- 楼栋表单 -->
    <el-dialog v-model="buildingOpen" :title="buildingTitle" width="480px" append-to-body>
      <el-form ref="buildingRef" :model="buildingForm" :rules="buildingRules" label-width="90px">
        <el-form-item label="楼栋名称" prop="name">
          <el-input v-model="buildingForm.name" placeholder="如 教学楼A" />
        </el-form-item>
        <el-form-item label="校区" prop="campus">
          <el-input v-model="buildingForm.campus" placeholder="如 主校区" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="buildingForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="buildingOpen = false">取 消</el-button>
        <el-button type="primary" @click="submitBuilding">确 定</el-button>
      </template>
    </el-dialog>

    <!-- 教室表单 -->
    <el-dialog v-model="classroomOpen" :title="classroomTitle" width="480px" append-to-body>
      <el-form ref="classroomRef" :model="classroomForm" :rules="classroomRules" label-width="90px">
        <el-form-item label="所属楼栋" prop="buildingId">
          <el-select v-model="classroomForm.buildingId" placeholder="请选择楼栋" style="width: 100%">
            <el-option v-for="b in buildings" :key="b.id" :label="b.name" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="房间号" prop="roomNo">
          <el-input v-model="classroomForm.roomNo" placeholder="如 301" />
        </el-form-item>
        <el-form-item label="楼层" prop="floor">
          <el-input-number v-model="classroomForm.floor" :min="1" :max="30" />
        </el-form-item>
        <el-form-item label="座位数" prop="capacity">
          <el-input-number v-model="classroomForm.capacity" :min="0" :max="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="classroomOpen = false">取 消</el-button>
        <el-button type="primary" @click="submitClassroom">确 定</el-button>
      </template>
    </el-dialog>

    <!-- 考场表单 -->
    <el-dialog v-model="examRoomOpen" :title="examRoomTitle" width="480px" append-to-body>
      <el-form ref="examRoomRef" :model="examRoomForm" :rules="examRoomRules" label-width="90px">
        <el-form-item label="所属教室" prop="classroomId">
          <el-select v-model="examRoomForm.classroomId" placeholder="请选择教室" style="width: 100%">
            <el-option v-for="c in classrooms" :key="c.id" :label="classroomLabel(c.id)" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="考场编号" prop="roomCode">
          <el-input v-model="examRoomForm.roomCode" placeholder="如 A101" />
        </el-form-item>
        <el-form-item label="座位数" prop="seatCount">
          <el-input-number v-model="examRoomForm.seatCount" :min="0" :max="500" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="examRoomForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="examRoomOpen = false">取 消</el-button>
        <el-button type="primary" @click="submitExamRoom">确 定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="Exam">
import { ref, reactive, computed, getCurrentInstance, onMounted } from 'vue'
import { listBuilding, getBuilding, addBuilding, updateBuilding, delBuilding } from '@/api/exam/building'
import { listClassroom, getClassroom, addClassroom, updateClassroom, delClassroom } from '@/api/exam/classroom'
import { listExamRoom, getExamRoom, addExamRoom, updateExamRoom, delExamRoom } from '@/api/exam/examRoom'

const { proxy } = getCurrentInstance()

const loading = ref(false)
const activeTab = ref('building')
const buildings = ref([])
const classrooms = ref([])
const examRooms = ref([])
const treeData = ref([])

const classroomFilter = reactive({ buildingId: undefined })
const examRoomFilter = reactive({ classroomId: undefined })

/** 一次把三层数据拉齐，前端组装树和表格（数据量小，不分页） */
async function loadAll() {
  loading.value = true
  try {
    const [b, c, e] = await Promise.all([
      listBuilding({ pageNum: 1, pageSize: 999 }),
      listClassroom({ pageNum: 1, pageSize: 999 }),
      listExamRoom({ pageNum: 1, pageSize: 999 })
    ])
    buildings.value = b.rows || []
    classrooms.value = c.rows || []
    examRooms.value = e.rows || []
    buildTree()
  } finally {
    loading.value = false
  }
}

function buildTree() {
  treeData.value = buildings.value.map(b => ({
    key: 'b-' + b.id,
    label: b.name,
    level: 1,
    id: b.id,
    children: classrooms.value
      .filter(c => c.buildingId === b.id)
      .map(c => ({
        key: 'c-' + c.id,
        label: c.roomNo + ' 室',
        level: 2,
        id: c.id,
        children: examRooms.value
          .filter(e => e.classroomId === c.id)
          .map(e => ({ key: 'e-' + e.id, label: e.roomCode, level: 3, id: e.id }))
      }))
  }))
}

function handleNodeClick(data) {
  if (data.level === 1) {
    activeTab.value = 'classroom'
    classroomFilter.buildingId = data.id
  } else if (data.level === 2) {
    activeTab.value = 'examroom'
    examRoomFilter.classroomId = data.id
  } else {
    activeTab.value = 'examroom'
    examRoomFilter.classroomId = undefined
  }
}

const classroomTable = computed(() =>
  classroomFilter.buildingId
    ? classrooms.value.filter(c => c.buildingId === classroomFilter.buildingId)
    : classrooms.value
)

const examRoomTable = computed(() =>
  examRoomFilter.classroomId
    ? examRooms.value.filter(e => e.classroomId === examRoomFilter.classroomId)
    : examRooms.value
)

function buildingName(id) {
  const item = buildings.value.find(b => b.id === id)
  return item ? item.name : '-'
}

function classroomLabel(id) {
  const item = classrooms.value.find(c => c.id === id)
  return item ? buildingName(item.buildingId) + ' / ' + item.roomNo : '-'
}

// ==================== 楼栋 ====================
const buildingOpen = ref(false)
const buildingTitle = ref('')
const buildingForm = ref({})
const buildingRules = {
  name: [{ required: true, message: '楼栋名称不能为空', trigger: 'blur' }]
}

function handleAddBuilding() {
  buildingForm.value = { name: undefined, campus: undefined, remark: undefined }
  buildingTitle.value = '新增楼栋'
  buildingOpen.value = true
  proxy.resetForm('buildingRef')
}

function handleEditBuilding(row) {
  proxy.resetForm('buildingRef')
  getBuilding(row.id).then(res => {
    buildingForm.value = res.data
    buildingTitle.value = '修改楼栋'
    buildingOpen.value = true
  })
}

function submitBuilding() {
  proxy.$refs['buildingRef'].validate(valid => {
    if (!valid) return
    const action = buildingForm.value.id ? updateBuilding(buildingForm.value) : addBuilding(buildingForm.value)
    action.then(() => {
      proxy.$modal.msgSuccess(buildingForm.value.id ? '修改成功' : '新增成功')
      buildingOpen.value = false
      loadAll()
    })
  })
}

function handleDelBuilding(row) {
  proxy.$modal.confirm('确认删除楼栋「' + row.name + '」吗？楼下还有教室时会被拒绝。').then(() => {
    return delBuilding(row.id)
  }).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    loadAll()
  }).catch(() => {})
}

// ==================== 教室 ====================
const classroomOpen = ref(false)
const classroomTitle = ref('')
const classroomForm = ref({})
const classroomRules = {
  buildingId: [{ required: true, message: '请选择所属楼栋', trigger: 'change' }],
  roomNo: [{ required: true, message: '房间号不能为空', trigger: 'blur' }]
}

function handleAddClassroom() {
  proxy.resetForm('classroomRef')
  classroomForm.value = {
    buildingId: classroomFilter.buildingId,
    roomNo: undefined,
    floor: 1,
    capacity: 40
  }
  classroomTitle.value = '新增教室'
  classroomOpen.value = true
}

function handleEditClassroom(row) {
  proxy.resetForm('classroomRef')
  getClassroom(row.id).then(res => {
    classroomForm.value = res.data
    classroomTitle.value = '修改教室'
    classroomOpen.value = true
  })
}

function submitClassroom() {
  proxy.$refs['classroomRef'].validate(valid => {
    if (!valid) return
    const action = classroomForm.value.id ? updateClassroom(classroomForm.value) : addClassroom(classroomForm.value)
    action.then(() => {
      proxy.$modal.msgSuccess(classroomForm.value.id ? '修改成功' : '新增成功')
      classroomOpen.value = false
      loadAll()
    })
  })
}

function handleDelClassroom(row) {
  proxy.$modal.confirm('确认删除教室「' + row.roomNo + '」吗？教室下还有考场时会被拒绝。').then(() => {
    return delClassroom(row.id)
  }).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    loadAll()
  }).catch(() => {})
}

// ==================== 考场 ====================
const examRoomOpen = ref(false)
const examRoomTitle = ref('')
const examRoomForm = ref({})
const examRoomRules = {
  classroomId: [{ required: true, message: '请选择所属教室', trigger: 'change' }],
  roomCode: [{ required: true, message: '考场编号不能为空', trigger: 'blur' }]
}

function handleAddExamRoom() {
  proxy.resetForm('examRoomRef')
  examRoomForm.value = {
    classroomId: examRoomFilter.classroomId,
    roomCode: undefined,
    seatCount: 30,
    status: 1
  }
  examRoomTitle.value = '新增考场'
  examRoomOpen.value = true
}

function handleEditExamRoom(row) {
  proxy.resetForm('examRoomRef')
  getExamRoom(row.id).then(res => {
    examRoomForm.value = res.data
    examRoomTitle.value = '修改考场'
    examRoomOpen.value = true
  })
}

function submitExamRoom() {
  proxy.$refs['examRoomRef'].validate(valid => {
    if (!valid) return
    const action = examRoomForm.value.id ? updateExamRoom(examRoomForm.value) : addExamRoom(examRoomForm.value)
    action.then(() => {
      proxy.$modal.msgSuccess(examRoomForm.value.id ? '修改成功' : '新增成功')
      examRoomOpen.value = false
      loadAll()
    })
  })
}

function handleDelExamRoom(row) {
  proxy.$modal.confirm('确认删除考场「' + row.roomCode + '」吗？考场下还有摄像头或场次时会被拒绝。').then(() => {
    return delExamRoom(row.id)
  }).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    loadAll()
  }).catch(() => {})
}

onMounted(loadAll)
</script>

<style scoped>
.tree-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.node-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.mb8 {
  margin-bottom: 8px;
}
</style>
