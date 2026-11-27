<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch">
      <el-form-item label="所属考场" prop="examRoomId">
        <el-select v-model="queryParams.examRoomId" placeholder="全部考场" clearable style="width: 160px">
          <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="全部" clearable style="width: 130px">
          <el-option label="录制中" value="RECORDING" />
          <el-option label="已完成" value="COMPLETED" />
        </el-select>
      </el-form-item>
      <el-form-item label="录制日期">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="-"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 240px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-radio-group v-model="viewMode" @change="onViewChange">
          <el-radio-button value="group">按考试分组</el-radio-button>
          <el-radio-button value="list">录像列表</el-radio-button>
        </el-radio-group>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <!-- 分组视图：一行一场考试，展开看该场次下各考场的录像 -->
    <el-table v-if="viewMode === 'group'" v-loading="groupLoading" :data="groupList" row-key="sessionId">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="expand-box">
            <el-table :data="row.records" size="small">
              <el-table-column label="缩略图" width="120">
                <template #default="scope">
                  <el-image
                    v-if="scope.row.thumbPath"
                    :src="'/record' + scope.row.thumbPath"
                    :preview-src-list="['/record' + scope.row.thumbPath]"
                    preview-teleported
                    fit="cover"
                    style="width: 96px; height: 54px; border-radius: 4px"
                  />
                  <span v-else class="no-thumb">无</span>
                </template>
              </el-table-column>
              <el-table-column label="考场" prop="roomCode" width="90" />
              <el-table-column label="开始时间" prop="startTime" width="170" />
              <el-table-column label="时长" width="90">
                <template #default="scope">{{ formatDuration(scope.row.durationSec) }}</template>
              </el-table-column>
              <el-table-column label="大小" width="95">
                <template #default="scope">{{ formatSize(scope.row.fileSize) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="140">
                <template #default="scope">
                  <el-button link type="primary" :disabled="!scope.row.filePath" @click="handlePlay(scope.row)">
                    回放
                  </el-button>
                  <el-button link type="primary" :disabled="!scope.row.filePath" @click="handleDownload(scope.row)">
                    下载
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="考试名称" min-width="200">
        <template #default="{ row }">
          <span class="exam-name">{{ row.name }}</span>
        </template>
      </el-table-column>
      <el-table-column label="科目" prop="subject" width="130" />
      <el-table-column label="日期" prop="date" width="120" />
      <el-table-column label="考场数" width="110" align="center">
        <template #default="{ row }">{{ row.roomCount }} 个考场</template>
      </el-table-column>
      <el-table-column label="总大小" width="110" align="center">
        <template #default="{ row }">{{ formatSize(row.totalSize) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ARCHIVED' ? 'success' : 'danger'" size="small" effect="light">
            {{ row.status === 'ARCHIVED' ? '已归档' : '归档中' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="录像数" prop="recordCount" width="90" align="center" />
    </el-table>

    <el-table v-if="viewMode === 'list'" v-loading="loading" :data="recordList">
      <el-table-column label="缩略图" width="150" align="center">
        <template #default="{ row }">
          <el-image
            v-if="row.thumbPath"
            :src="'/record' + row.thumbPath"
            :preview-src-list="['/record' + row.thumbPath]"
            preview-teleported
            fit="cover"
            style="width: 120px; height: 68px; border-radius: 4px"
          />
          <span v-else class="no-thumb">无缩略图</span>
        </template>
      </el-table-column>
      <el-table-column label="所属考场" width="110">
        <template #default="{ row }">{{ roomCode(row.examRoomId) }}</template>
      </el-table-column>
      <el-table-column label="开始时间" prop="startTime" width="165" />
      <el-table-column label="结束时间" prop="endTime" width="165" />
      <el-table-column label="时长" width="100" align="center">
        <template #default="{ row }">{{ formatDuration(row.durationSec) }}</template>
      </el-table-column>
      <el-table-column label="大小" width="100" align="center">
        <template #default="{ row }">{{ formatSize(row.fileSize) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.status === 'RECORDING'" type="danger" size="small">录制中</el-tag>
          <el-tag v-else type="success" size="small">已完成</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            :disabled="!row.filePath"
            @click="handlePlay(row)"
            v-hasPermi="['record:query']"
          >回放</el-button>
          <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['record:remove']">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-if="viewMode === 'list'"
      v-show="total > 0"
      :total="total"
      v-model:page="queryParams.pageNum"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <!-- 回放 -->
    <el-dialog v-model="playOpen" :title="playTitle" width="880px" append-to-body destroy-on-close>
      <video
        v-if="playUrl"
        :src="playUrl"
        controls
        autoplay
        style="width: 100%; max-height: 62vh; background: #000"
      ></video>
      <el-empty v-else description="录像文件不存在或已被清理" />
      <div v-if="playUrl" class="play-tip">
        <a :href="playUrl" target="_blank" download>下载录像</a>
      </div>
    </el-dialog>
  </div>
</template>

<script setup name="Archive">
import { ref, reactive, getCurrentInstance, onMounted } from 'vue'
import { listRecord, delRecord, getRecordGrouped } from '@/api/exam/record'
import { listExamRoom } from '@/api/exam/examRoom'

const { proxy } = getCurrentInstance()

/** group = 按考试分组（默认），list = 逐条录像 */
const viewMode = ref('group')
const groupList = ref([])
const groupLoading = ref(false)

const recordList = ref([])
const rooms = ref([])
const dateRange = ref([])
const loading = ref(true)
const showSearch = ref(true)
const total = ref(0)
const playOpen = ref(false)
const playUrl = ref('')
const playTitle = ref('')

const data = reactive({
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    examRoomId: undefined,
    status: undefined
  }
})

const { queryParams } = toRefs(data)

function roomCode(id) {
  const room = rooms.value.find(item => item.id === id)
  return room ? room.roomCode : '-'
}

function formatDuration(sec) {
  const total = Number(sec) || 0
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  const pad = n => String(n).padStart(2, '0')
  return h > 0 ? h + ':' + pad(m) + ':' + pad(s) : pad(m) + ':' + pad(s)
}

function formatSize(bytes) {
  const size = Number(bytes) || 0
  if (size === 0) {
    return '-'
  }
  if (size < 1024 * 1024) {
    return (size / 1024).toFixed(0) + ' KB'
  }
  return (size / 1024 / 1024).toFixed(1) + ' MB'
}

function getList() {
  loading.value = true
  const params = { ...queryParams.value }
  if (dateRange.value && dateRange.value.length === 2) {
    params.startDate = dateRange.value[0]
    params.endDate = dateRange.value[1]
  }
  listRecord(params).then(res => {
    recordList.value = res.rows || []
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

function handlePlay(row) {
  const room = rooms.value.find(item => item.id === row.examRoomId)
  const code = row.roomCode || (room ? room.roomCode : '录像')
  playTitle.value = code + ' · ' + (row.startTime || '')
  playUrl.value = '/record' + row.filePath
  playOpen.value = true
}

function handleDownload(row) {
  if (!row.filePath) {
    return
  }
  const link = document.createElement('a')
  link.href = '/record' + row.filePath
  link.download = row.filePath.split('/').pop()
  link.target = '_blank'
  link.click()
}

function handleDelete(row) {
  proxy.$modal.confirm('删除后录像文件也会一起删除，确认吗？').then(() => {
    return delRecord(row.id)
  }).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    getList()
  }).catch(() => {})
}

function getGrouped() {
  groupLoading.value = true
  getRecordGrouped().then(res => {
    groupList.value = res.data || []
    groupLoading.value = false
  }).catch(() => {
    groupLoading.value = false
  })
}

function onViewChange() {
  if (viewMode.value === 'group') {
    getGrouped()
  } else {
    getList()
  }
}

onMounted(() => {
  loadRooms()
  getGrouped()
})
</script>

<style scoped>
.no-thumb {
  color: #b0bcc9;
  font-size: 12px;
}

.expand-box {
  padding: 8px 16px 8px 48px;
  background: #fafbfc;
}

.exam-name {
  font-weight: 500;
  color: #1f2d3d;
}

.play-tip {
  margin-top: 10px;
  text-align: right;
  font-size: 13px;
}

.play-tip a {
  color: #146cd9;
  text-decoration: none;
}
</style>
