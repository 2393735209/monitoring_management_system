<template>
  <div class="app-container video-page">
    <!-- 筛选 -->
    <el-form :inline="true" class="filter-bar">
      <el-form-item label="状态">
        <el-radio-group v-model="queryParams.status" @change="handleQuery">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="RECORDING">正在录制</el-radio-button>
          <el-radio-button value="COMPLETED">已完成</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="考场">
        <el-select v-model="queryParams.examRoomId" placeholder="全部考场" clearable style="width: 150px" @change="handleQuery">
          <el-option v-for="room in rooms" :key="room.id" :label="room.roomCode" :value="room.id" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button icon="Refresh" @click="handleQuery">刷新</el-button>
      </el-form-item>
    </el-form>

    <!-- 卡片网格：只显示封面，点进去才播放 -->
    <div v-loading="loading" class="video-grid">
      <div
        v-for="row in recordList"
        :key="row.id"
        class="video-card"
        @click="openPlayer(row)"
      >
        <div class="cover">
          <img v-if="row.thumbPath" :src="'/record' + row.thumbPath" :alt="row.roomCode" />
          <div v-else class="cover-placeholder">
            {{ row.status === 'RECORDING' ? '录制中' : '无缩略图' }}
          </div>

          <span v-if="row.status === 'RECORDING'" class="live-badge"><i></i>LIVE</span>
          <span class="duration">{{ formatDuration(row.durationSec) }}</span>

          <div class="play-mask">
            <span class="play-icon">▶</span>
            <span class="play-text">{{ row.status === 'RECORDING' ? '观看实时画面' : '回放录像' }}</span>
          </div>
        </div>

        <div class="info">
          <div class="line-1">
            <b>{{ roomCode(row.examRoomId) }}</b>
            <span class="size">{{ formatSize(row.fileSize) }}</span>
          </div>
          <div class="line-2">{{ row.startTime }}</div>
        </div>
      </div>

      <el-empty v-if="!loading && !recordList.length" description="还没有录像，去实时监控页点「开始录制」" class="empty" />
    </div>

    <pagination
      v-show="total > 0"
      :total="total"
      v-model:page="queryParams.pageNum"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <!-- 播放弹窗：录制中走 FLV，已完成走 MP4 -->
    <el-dialog v-model="playerOpen" :title="playerTitle" width="900px" append-to-body destroy-on-close @closed="closePlayer">
      <video v-if="playMode === 'mp4'" :src="playUrl" controls autoplay style="width: 100%; max-height: 62vh; background: #000"></video>
      <video v-else ref="liveVideoRef" muted autoplay playsinline style="width: 100%; max-height: 62vh; background: #000"></video>
      <el-empty v-if="playMode === 'empty'" description="录像文件不存在或已被清理" />
    </el-dialog>
  </div>
</template>

<script setup name="VideoManage">
import { ref, reactive, nextTick, onUnmounted, getCurrentInstance } from 'vue'
import flvjs from 'flv.js'
import { listRecord } from '@/api/exam/record'
import { getPlayUrl as getCameraPlayUrl } from '@/api/exam/camera'
import { listExamRoom } from '@/api/exam/examRoom'

const { proxy } = getCurrentInstance()

const recordList = ref([])
const rooms = ref([])
const loading = ref(true)
const total = ref(0)

const playerOpen = ref(false)
const playerTitle = ref('')
const playMode = ref('mp4')
const playUrl = ref('')
const liveVideoRef = ref(null)
let livePlayer = null

const queryParams = reactive({
  pageNum: 1,
  pageSize: 12,
  status: '',
  examRoomId: undefined
})

function roomCode(id) {
  const room = rooms.value.find(item => item.id === id)
  return room ? room.roomCode : '-'
}

function formatDuration(sec) {
  const total = Number(sec) || 0
  const m = Math.floor(total / 60)
  const s = total % 60
  return String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0')
}

function formatSize(bytes) {
  const size = Number(bytes) || 0
  if (size === 0) {
    return '—'
  }
  return size < 1024 * 1024
    ? (size / 1024).toFixed(0) + ' KB'
    : (size / 1024 / 1024).toFixed(1) + ' MB'
}

function getList() {
  loading.value = true
  const params = { ...queryParams }
  if (!params.status) {
    delete params.status
  }
  if (!params.examRoomId) {
    delete params.examRoomId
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
  queryParams.pageNum = 1
  getList()
}

function openPlayer(row) {
  playerTitle.value = roomCode(row.examRoomId) + ' · ' + (row.startTime || '')
  playerOpen.value = true

  if (row.status === 'RECORDING') {
    playMode.value = 'flv'
    nextTick(async () => {
      try {
        const res = await getCameraPlayUrl(row.cameraId)
        startLive(res.data)
      } catch (e) {
        playMode.value = 'empty'
      }
    })
    return
  }

  if (!row.filePath) {
    playMode.value = 'empty'
    return
  }
  playMode.value = 'mp4'
  playUrl.value = '/record' + row.filePath
}

function startLive(url) {
  if (!url || !liveVideoRef.value || !flvjs.isSupported()) {
    playMode.value = 'empty'
    return
  }
  const player = flvjs.createPlayer(
    { type: 'flv', url: url, isLive: true, hasAudio: false },
    { enableStashBuffer: true, stashInitialSize: 384, autoCleanupSourceBuffer: true }
  )
  player.attachMediaElement(liveVideoRef.value)
  player.load()
  try {
    player.play()
  } catch (e) {
    // 自动播放被拦时不阻塞
  }
  livePlayer = player
}

function stopLive() {
  if (!livePlayer) {
    return
  }
  try {
    livePlayer.pause()
    livePlayer.unload()
    livePlayer.detachMediaElement()
    livePlayer.destroy()
  } catch (e) {
    // 忽略
  }
  livePlayer = null
}

function closePlayer() {
  stopLive()
  playUrl.value = ''
  playMode.value = 'mp4'
}

onUnmounted(() => {
  stopLive()
})

loadRooms()
getList()
</script>

<style lang="scss" scoped>
.video-page {
  .filter-bar {
    margin-bottom: 4px;
  }
}

.video-grid {
  min-height: 240px;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.video-card {
  background: #ffffff;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  transition: transform 0.18s, box-shadow 0.18s;

  &:hover {
    transform: translateY(-3px);
    box-shadow: 0 8px 20px rgba(0, 0, 0, 0.12);

    .play-mask {
      opacity: 1;
    }
  }

  .cover {
    position: relative;
    padding-top: 56.25%; /* 16:9 */
    background: #0a1626;
    overflow: hidden;

    img {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      object-fit: cover;
    }

    .cover-placeholder {
      position: absolute;
      inset: 0;
      display: flex;
      align-items: center;
      justify-content: center;
      color: #6b7c93;
      font-size: 13px;
      letter-spacing: 1px;
    }

    .live-badge {
      position: absolute;
      top: 8px;
      left: 8px;
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 1px 7px;
      border-radius: 3px;
      background: #ff5c46;
      color: #ffffff;
      font-size: 11px;

      i {
        width: 5px;
        height: 5px;
        border-radius: 50%;
        background: #ffffff;
        animation: blink 1.2s infinite;
      }
    }

    .duration {
      position: absolute;
      right: 8px;
      bottom: 8px;
      padding: 1px 6px;
      border-radius: 3px;
      background: rgba(0, 0, 0, 0.65);
      color: #ffffff;
      font-size: 11px;
      font-variant-numeric: tabular-nums;
    }

    .play-mask {
      position: absolute;
      inset: 0;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: 8px;
      background: rgba(7, 20, 38, 0.55);
      opacity: 0;
      transition: opacity 0.18s;

      .play-icon {
        width: 44px;
        height: 44px;
        border-radius: 50%;
        border: 2px solid rgba(255, 255, 255, 0.85);
        color: #ffffff;
        font-size: 16px;
        display: flex;
        align-items: center;
        justify-content: center;
        padding-left: 3px;
      }

      .play-text {
        color: #ffffff;
        font-size: 12px;
      }
    }
  }

  .info {
    padding: 9px 12px 11px;

    .line-1 {
      display: flex;
      justify-content: space-between;
      align-items: baseline;

      b {
        font-size: 13px;
        color: #1f2d3d;
      }

      .size {
        font-size: 11px;
        color: #98a6b8;
      }
    }

    .line-2 {
      margin-top: 4px;
      font-size: 11px;
      color: #8492a6;
    }
  }
}

@keyframes blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.2;
  }
}

.empty {
  grid-column: 1 / -1;
}

@media (max-width: 1400px) {
  .video-grid {
    grid-template-columns: repeat(3, 1fr);
  }
}

@media (max-width: 1000px) {
  .video-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
