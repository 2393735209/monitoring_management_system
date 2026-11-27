<template>
  <div class="dashboard">
    <!-- 顶部统计条 -->
    <div class="stat-bar">
      <div class="stat-item">
        <div class="value">{{ overview.onlineCamera }}<em>/{{ overview.totalCamera }}</em></div>
        <div class="label">设备在线</div>
      </div>
      <div class="stat-item">
        <div class="value">{{ overview.recordingCount }}</div>
        <div class="label">正在录制</div>
      </div>
      <div class="stat-item">
        <div class="value">{{ formatSize(overview.todayRecordSize) }}</div>
        <div class="label">今日已归档</div>
      </div>
      <div class="stat-item">
        <div class="value" :class="{ warn: overview.pendingAlertCount > 0 }">{{ overview.pendingAlertCount }}</div>
        <div class="label">待处理异常</div>
      </div>
    </div>

    <!-- 视频墙：≤4 路 2×2，5~6 路 3×2 -->
    <div class="video-grid" :class="gridClass">
      <div
        v-for="cell in cells"
        :key="cell.examRoomId"
        class="video-cell"
        @dblclick="openZoom(cell)"
      >
        <video
          :ref="el => setVideoRef(cell.examRoomId, el)"
          muted
          autoplay
          playsinline
        ></video>

        <div class="cell-top">
          <span class="room-code">{{ cell.roomCode }}</span>
          <span v-if="live[cell.examRoomId] && live[cell.examRoomId].recording" class="rec-tag">
            <i class="dot"></i>录制中 {{ formatDuration(live[cell.examRoomId].durationSec) }}
          </span>
          <span v-else class="idle-tag">未录制</span>
        </div>

        <div class="cell-bottom">
          <span class="subject">{{ subjectText(cell) }}</span>
          <span class="occupancy">
            在座 {{ live[cell.examRoomId] ? live[cell.examRoomId].personCount : 0 }}
            / {{ cell.seatCount || 0 }}
          </span>
        </div>

        <div class="cell-actions">
          <button
            class="action-btn"
            :class="isRecording(cell) ? 'btn-stop' : 'btn-rec'"
            :disabled="recBusy[cell.examRoomId]"
            v-hasPermi="['record:start']"
            @click.stop="toggleRecord(cell)"
            @dblclick.stop
          >
            {{ recBusy[cell.examRoomId] ? '处理中…' : (isRecording(cell) ? '停止录制' : '开始录制') }}
          </button>
          <button
            class="action-btn btn-alert"
            v-hasPermi="['alert:add']"
            @click.stop="openAlert(cell)"
            @dblclick.stop
          >
            记录异常
          </button>
        </div>

        <div v-if="playErrors[cell.examRoomId]" class="play-error">
          {{ playErrors[cell.examRoomId] }}
        </div>

        <div v-if="live[cell.examRoomId] && !live[cell.examRoomId].onlineStatus" class="offline-mask">
          <span>设备离线</span>
        </div>
      </div>

      <div v-if="!cells.length" class="empty">
        <p>还没有启用的考场</p>
        <p class="sub">去「考务管理 → 考场管理」把考场状态设为启用，并给考场添加摄像头</p>
      </div>
    </div>

    <!-- 双击放大 -->
    <div v-if="zoomed" class="zoom-layer" @click.self="closeZoom">
      <video ref="zoomVideoRef" muted autoplay playsinline></video>
      <div class="zoom-bar">
        <span class="zoom-title">{{ zoomed.roomCode }} · {{ subjectText(zoomed) }}</span>
        <div class="zoom-actions">
          <el-button
            type="danger"
            size="small"
            v-hasPermi="['alert:add']"
            @click.stop="openAlert(zoomed)"
          >记录异常</el-button>
          <span class="zoom-hint">ESC 或点击空白处退出</span>
        </div>
      </div>
    </div>

    <!-- 异常上报：打开就截图，巡考员确认画面后再选类型和危险程度 -->
    <el-dialog v-model="alertOpen" title="上报异常" width="520px" append-to-body>
      <el-form label-width="80px">
        <el-form-item label="考场">
          <el-input :model-value="alertForm.roomCode" disabled />
        </el-form-item>
        <el-form-item label="现场画面">
          <div v-loading="snapLoading" element-loading-text="正在截取…" class="snap-box">
            <img v-if="alertForm.snapshotBase64" :src="alertForm.snapshotBase64" alt="现场画面" />
            <span v-else-if="!snapLoading" class="snap-fail">{{ snapError || '暂无画面' }}</span>
          </div>
        </el-form-item>
        <el-form-item label="异常类型" required>
          <el-radio-group v-model="alertForm.alertType">
            <el-radio-button
              v-for="item in MANUAL_TYPES"
              :key="item.value"
              :value="item.value"
            >{{ item.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="危险程度" required>
          <el-radio-group v-model="alertForm.severity">
            <el-radio-button
              v-for="item in SEVERITIES"
              :key="item.value"
              :value="item.value"
            >{{ item.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述">
          <el-input
            v-model="alertForm.description"
            type="textarea"
            :rows="2"
            placeholder="简单描述看到的情况（选填）"
          />
        </el-form-item>
      </el-form>
      <div class="alert-tip">上面这张图会原样存证，提交前请确认画面是否对得上</div>
      <template #footer>
        <el-button @click="alertOpen = false">取 消</el-button>
        <el-button type="primary" :loading="alertSubmitting" @click="submitAlert">提 交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="MonitorLive">
import { ref, reactive, computed, onMounted, onUnmounted, nextTick, getCurrentInstance } from 'vue'
import flvjs from 'flv.js'
import { getMonitorGrid, getMonitorStatus, getStatOverview } from '@/api/monitor'
import { addAlert, getAlertSnapshot } from '@/api/exam/alert'
import { startRecord, stopRecord } from '@/api/exam/record'

const { proxy } = getCurrentInstance()

/** 人工上报可选类型；设备离线由系统自动写，不给人工选 */
const MANUAL_TYPES = [
  { value: 'SIGNAL', label: '画面异常' },
  { value: 'TALK', label: '交头接耳' },
  { value: 'LEAVE', label: '离座走动' },
  { value: 'OTHER', label: '其他' }
]

/** 危险程度三档，必选 */
const SEVERITIES = [
  { value: 'HIGH', label: '高危' },
  { value: 'SUSPECT', label: '疑似' },
  { value: 'LOW', label: '小概率' }
]

/** 每个格子单独的"正在处理"标记，避免连点 */
const recBusy = reactive({})

const alertOpen = ref(false)
const alertSubmitting = ref(false)
const snapLoading = ref(false)
const snapError = ref('')
const alertForm = reactive({
  examRoomId: null,
  roomCode: '',
  alertType: '',
  severity: '',
  description: '',
  snapshotBase64: ''
})

const cells = ref([])
/** 5 路以上切成 3 列，4 路以内保持 2×2 */
const gridClass = computed(() => (cells.value.length > 4 ? 'cols-3' : 'cols-2'))
const live = reactive({})
/** 每个格子的播放错误，直接显示在画面上，不用每次开 F12 */
const playErrors = reactive({})
const overview = reactive({
  onlineCamera: 0,
  totalCamera: 0,
  recordingCount: 0,
  todayRecordSize: 0,
  pendingAlertCount: 0
})
const zoomed = ref(null)
const zoomVideoRef = ref(null)

const videoEls = {}
const players = {}
const reconnectTimers = {}
const lastTimes = {}
let zoomPlayer = null
let statusTimer = null
let overviewTimer = null
let stallTimer = null

/** 断流或卡死后延迟重连，避免一直黑屏/定格 */
const RECONNECT_DELAY = 3000

/**
 * 给每个格子登记 video 元素。
 * 元素一挂载就尝试建播放器——只靠 nextTick 后统一创建，
 * 在 v-for + 函数 ref 的情况下第一个格子有时拿不到元素，表现为首格黑屏。
 */
function setVideoRef(roomId, el) {
  if (!el) {
    return
  }
  videoEls[roomId] = el
  const cell = cells.value.find(item => item.examRoomId === roomId)
  if (cell) {
    ensurePlayer(cell)
  }
}

/** 幂等：该格已经有播放器就直接返回，没有就补一个 */
function ensurePlayer(cell) {
  const roomId = cell.examRoomId
  if (players[roomId]) {
    return true
  }
  const el = videoEls[roomId]
  if (!el || !cell.playUrl) {
    console.warn('[monitor] 跳过播放器创建 room=' + roomId + ' el=' + !!el + ' url=' + cell.playUrl)
    return false
  }
  players[roomId] = createPlayer(cell.playUrl, el)
  bindPlayerEvents(cell)
  return !!players[roomId]
}

/** 创建并启动一个 flv 播放器 */
function createPlayer(url, el) {
  if (!url || !el || !flvjs.isSupported()) {
    return null
  }
  const player = flvjs.createPlayer(
    { type: 'flv', url: url, isLive: true, hasAudio: false },
    {
      // 监控大屏优先流畅而不是低延迟：允许 flv.js 内部缓冲，
      // 设成 false 追求低延迟的代价是一有波动就 underrun，画面不停转圈
      enableStashBuffer: true,
      stashInitialSize: 384,
      // 长时间播放必须开，否则 SourceBuffer 只增不减，播一会儿就卡死
      autoCleanupSourceBuffer: true,
      autoCleanupMaxBackwardDuration: 30,
      autoCleanupMinBackwardDuration: 15
    }
  )
  player.attachMediaElement(el)
  player.load()
  try {
    player.play()
  } catch (e) {
    // 个别浏览器自动播放被拦，画面区域会黑着，但不影响其他路
  }
  return player
}

/** 销毁并 3 秒后重建，用于断流和卡死恢复 */
function scheduleReconnect(cell) {
  const roomId = cell.examRoomId
  if (reconnectTimers[roomId]) {
    return
  }
  reconnectTimers[roomId] = setTimeout(() => {
    delete reconnectTimers[roomId]
    destroyPlayer(roomId)
    players[roomId] = createPlayer(cell.playUrl, videoEls[roomId])
    bindPlayerEvents(cell)
  }, RECONNECT_DELAY)
}

/** 监听播放器错误，触发重连，并把错误显示到画面上便于定位 */
function bindPlayerEvents(cell) {
  const player = players[cell.examRoomId]
  if (!player) {
    return
  }
  player.on(flvjs.Events.ERROR, (type, detail) => {
    playErrors[cell.examRoomId] = type + (detail ? ' / ' + detail : '')
    console.error('[monitor] room=' + cell.examRoomId + ' flv error', type, detail)
    scheduleReconnect(cell)
  })
  player.on(flvjs.Events.MEDIA_INFO, () => {
    playErrors[cell.examRoomId] = ''
  })
}

/**
 * 卡顿检测：currentTime 连续 6 秒不前进就重建
 * flv.js 在时间戳跳变或缓冲耗尽后不会自己恢复，必须手动重建
 */
function checkStall() {
  cells.value.forEach(cell => {
    const roomId = cell.examRoomId
    // 播放器根本没建起来（首格黑屏那种情况），先补建
    if (!players[roomId]) {
      ensurePlayer(cell)
      return
    }
    const video = videoEls[roomId]
    if (!video) {
      return
    }
    const current = video.currentTime
    const last = lastTimes[roomId]
    if (last !== undefined && last > 0 && current === last && !video.paused) {
      scheduleReconnect(cell)
    }
    lastTimes[roomId] = current
  })
}

function destroyPlayer(roomId) {
  const player = players[roomId]
  if (player) {
    try {
      player.pause()
      player.unload()
      player.detachMediaElement()
      player.destroy()
    } catch (e) {
      // 忽略销毁异常
    }
    delete players[roomId]
  }
  // 关键：把 video 元素也清空。不清的话浏览器解码器不会释放，
  // 来回切几次页面后新播放器就抢不到解码资源，表现为后面几路黑屏
  const el = videoEls[roomId]
  if (el) {
    try {
      el.pause()
      el.removeAttribute('src')
      el.load()
    } catch (e) {
      // 忽略
    }
  }
}

/** 拉一次大屏初始化数据，并为每格建播放器 */
async function loadGrid() {
  try {
    const res = await getMonitorGrid()
    cells.value = res.data || []
    await nextTick()
    cells.value.forEach(cell => ensurePlayer(cell))
  } catch (e) {
    proxy.$modal.msgError('大屏数据加载失败')
  }
}

async function pollStatus() {
  try {
    const res = await getMonitorStatus()
    ;(res.data || []).forEach(item => {
      live[item.examRoomId] = item
    })
  } catch (e) {
    // 轮询失败不弹窗，下一轮继续
  }
}

async function pollOverview() {
  try {
    const res = await getStatOverview()
    Object.assign(overview, res.data || {})
  } catch (e) {
    // 同上
  }
}

function openZoom(cell) {
  zoomed.value = cell
  nextTick(() => {
    zoomPlayer = createPlayer(cell.playUrl, zoomVideoRef.value)
  })
}

function closeZoom() {
  if (zoomPlayer) {
    try {
      zoomPlayer.pause()
      zoomPlayer.unload()
      zoomPlayer.detachMediaElement()
      zoomPlayer.destroy()
    } catch (e) {
      // 忽略
    }
    zoomPlayer = null
  }
  zoomed.value = null
}

function onKeydown(e) {
  if (e.key === 'Escape' && zoomed.value) {
    closeZoom()
  }
}

/** 有场次就显示科目，已结束的补个标记 */
function subjectText(cell) {
  if (!cell.subject) {
    return '暂无场次'
  }
  return cell.phase === 'FINISHED' ? cell.subject + '（已结束）' : cell.subject
}

function isRecording(cell) {
  const state = live[cell.examRoomId]
  return !!(state && state.recording)
}

/** 开始 / 停止录制；停止时后端要等 ZLM 封口再搬运，会慢几秒 */
async function toggleRecord(cell) {
  const roomId = cell.examRoomId
  if (recBusy[roomId]) {
    return
  }
  recBusy[roomId] = true
  const wasRecording = isRecording(cell)
  try {
    if (wasRecording) {
      await stopRecord(cell.cameraId)
      proxy.$modal.msgSuccess(cell.roomCode + ' 录像已保存到归档')
    } else {
      await startRecord(cell.cameraId)
      proxy.$modal.msgSuccess(cell.roomCode + ' 开始录制')
    }
    await pollStatus()
    // 统计条的"正在录制"也要立刻刷新，否则要等下一轮 10 秒
    pollOverview()
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    recBusy[roomId] = false
  }
}

/** 从某个格子打开上报弹窗：考场自动带入，同时立刻截一帧给巡考员确认 */
async function openAlert(cell) {
  alertForm.examRoomId = cell.examRoomId
  alertForm.roomCode = cell.roomCode
  alertForm.alertType = ''
  alertForm.severity = ''
  alertForm.description = ''
  alertForm.snapshotBase64 = ''
  snapError.value = ''
  alertOpen.value = true

  snapLoading.value = true
  try {
    const res = await getAlertSnapshot(cell.examRoomId)
    alertForm.snapshotBase64 = res.data || ''
    if (!alertForm.snapshotBase64) {
      snapError.value = '截图失败，提交时后端会再试一次'
    }
  } catch (e) {
    snapError.value = '截图失败，提交时后端会再试一次'
  } finally {
    snapLoading.value = false
  }
}

async function submitAlert() {
  if (!alertForm.alertType) {
    proxy.$modal.msgWarning('请先选择异常类型')
    return
  }
  if (!alertForm.severity) {
    proxy.$modal.msgWarning('请选择危险程度')
    return
  }
  alertSubmitting.value = true
  try {
    await addAlert({
      examRoomId: alertForm.examRoomId,
      alertType: alertForm.alertType,
      severity: alertForm.severity,
      description: alertForm.description,
      // 把预览的那一帧带回去，保证存证画面和巡考员看到的一致
      snapshotBase64: alertForm.snapshotBase64
    })
    alertOpen.value = false
    proxy.$modal.msgSuccess('已上报，画面已存证')
  } catch (e) {
    // 请求拦截器已经弹过错误提示
  } finally {
    alertSubmitting.value = false
  }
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
    return '0 MB'
  }
  if (size < 1024 * 1024 * 1024) {
    return (size / 1024 / 1024).toFixed(1) + ' MB'
  }
  return (size / 1024 / 1024 / 1024).toFixed(2) + ' GB'
}

onMounted(async () => {
  await loadGrid()
  pollStatus()
  pollOverview()
  statusTimer = setInterval(pollStatus, 3000)
  overviewTimer = setInterval(pollOverview, 10000)
  stallTimer = setInterval(checkStall, 6000)
  window.addEventListener('keydown', onKeydown)
})

onUnmounted(() => {
  clearInterval(statusTimer)
  clearInterval(overviewTimer)
  clearInterval(stallTimer)
  Object.keys(reconnectTimers).forEach(key => clearTimeout(reconnectTimers[key]))
  window.removeEventListener('keydown', onKeydown)
  Object.keys(players).forEach(destroyPlayer)
  if (zoomPlayer) {
    closeZoom()
  }
})
</script>

<style lang="scss" scoped>
.dashboard {
  height: calc(100vh - 50px);
  box-sizing: border-box;
  padding: 12px;
  background: #071426;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

/* ---------- 统计条 ---------- */
.stat-bar {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  flex-shrink: 0;
}

.stat-item {
  background: linear-gradient(180deg, #0e2743 0%, #0a1c31 100%);
  border: 1px solid rgba(255, 255, 255, 0.07);
  border-radius: 8px;
  padding: 10px 16px;
  display: flex;
  align-items: baseline;
  gap: 10px;

  .value {
    font-size: 22px;
    font-weight: 600;
    color: #eaf3ff;
    font-family: 'DIN Alternate', 'Helvetica Neue', Arial, sans-serif;

    em {
      font-size: 13px;
      font-style: normal;
      color: #7d90a8;
      margin-left: 2px;
    }

    &.warn {
      color: #ff5c46;
    }
  }

  .label {
    font-size: 12px;
    color: #8a9cb3;
    letter-spacing: 1px;
  }
}

/* ---------- 4 分屏 ---------- */
.video-grid {
  flex: 1;
  min-height: 0;
  display: grid;
  gap: 10px;

  &.cols-2 {
    grid-template-columns: 1fr 1fr;
    grid-template-rows: 1fr 1fr;
  }

  &.cols-3 {
    grid-template-columns: repeat(3, 1fr);
    grid-template-rows: 1fr 1fr;
  }
}

.video-cell {
  position: relative;
  background: #0a1626;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;

  video {
    width: 100%;
    height: 100%;
    object-fit: contain;
    background: #000;
    display: block;
  }

  .cell-top {
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    padding: 8px 12px;
    display: flex;
    justify-content: space-between;
    align-items: center;
    background: linear-gradient(180deg, rgba(0, 0, 0, 0.65) 0%, rgba(0, 0, 0, 0) 100%);
  }

  .room-code {
    color: #ffffff;
    font-size: 15px;
    font-weight: 600;
    letter-spacing: 1px;
  }

  .rec-tag {
    display: inline-flex;
    align-items: center;
    font-size: 12px;
    color: #ffd7d1;
    background: rgba(255, 92, 70, 0.18);
    border: 1px solid rgba(255, 92, 70, 0.5);
    border-radius: 10px;
    padding: 1px 8px;
    font-variant-numeric: tabular-nums;
  }

  .idle-tag {
    font-size: 12px;
    color: #7d90a8;
    background: rgba(255, 255, 255, 0.06);
    border-radius: 10px;
    padding: 1px 8px;
  }

  .dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: #ff5c46;
    margin-right: 6px;
    animation: rec-blink 1.2s infinite;
  }

  .cell-bottom {
    position: absolute;
    bottom: 0;
    left: 0;
    right: 0;
    padding: 8px 12px;
    display: flex;
    justify-content: space-between;
    align-items: center;
    font-size: 13px;
    color: #cfdced;
    background: linear-gradient(0deg, rgba(0, 0, 0, 0.7) 0%, rgba(0, 0, 0, 0) 100%);

    .occupancy {
      color: #7dd3fc;
      font-variant-numeric: tabular-nums;
    }
  }

  .offline-mask {
    position: absolute;
    inset: 0;
    background: rgba(7, 20, 38, 0.86);
    display: flex;
    align-items: center;
    justify-content: center;
    color: #6b7c93;
    font-size: 14px;
    letter-spacing: 3px;
  }

  .cell-actions {
    position: absolute;
    // 放在底部信息条上方，避开右上角的录制状态标签
    bottom: 48px;
    right: 10px;
    display: flex;
    gap: 6px;
    z-index: 3;
  }

  .action-btn {
    padding: 3px 10px;
    border: 1px solid rgba(255, 255, 255, 0.25);
    border-radius: 4px;
    // 常驻但低调：随时找得到，又不抢画面
    background: rgba(0, 0, 0, 0.55);
    color: #d6e2f0;
    font-size: 12px;
    cursor: pointer;
    opacity: 0.9;
    transition: opacity 0.18s, background 0.18s, color 0.18s, border-color 0.18s;

    &:disabled {
      cursor: not-allowed;
      opacity: 0.55;
    }

    &.btn-rec {
      border-color: rgba(32, 201, 151, 0.6);
      color: #7fe3c4;

      &:hover:not(:disabled) {
        background: #20c997;
        border-color: #20c997;
        color: #062b21;
      }
    }

    &.btn-stop {
      border-color: rgba(230, 162, 60, 0.6);
      color: #f0c07a;

      &:hover:not(:disabled) {
        background: #e6a23c;
        border-color: #e6a23c;
        color: #3a2a08;
      }
    }

    &.btn-alert {
      border-color: rgba(255, 92, 70, 0.5);
      color: #ff9a8c;

      &:hover:not(:disabled) {
        background: #ff5c46;
        border-color: #ff5c46;
        color: #ffffff;
      }
    }
  }

  .play-error {
    position: absolute;
    left: 50%;
    top: 50%;
    transform: translate(-50%, -50%);
    max-width: 82%;
    padding: 6px 10px;
    border-radius: 4px;
    background: rgba(0, 0, 0, 0.72);
    color: #ff8a7a;
    font-size: 12px;
    line-height: 1.5;
    word-break: break-all;
    z-index: 2;
  }
}

@keyframes rec-blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.15;
  }
}

/* ---------- 空状态 ---------- */
.empty {
  grid-column: 1 / -1;
  grid-row: 1 / -1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #6b7c93;
  font-size: 14px;

  .sub {
    font-size: 12px;
    color: #4d5f75;
    margin-top: 6px;
  }
}

/* ---------- 放大层 ---------- */
.zoom-layer {
  position: fixed;
  inset: 0;
  z-index: 3000;
  background: rgba(0, 0, 0, 0.94);
  display: flex;
  align-items: center;
  justify-content: center;

  video {
    max-width: 94vw;
    max-height: 88vh;
    background: #000;
  }

  .zoom-bar {
    position: absolute;
    left: 0;
    right: 0;
    bottom: 24px;
    display: flex;
    justify-content: space-between;
    padding: 0 32px;
    color: #cfdced;
    font-size: 13px;

    .zoom-title {
      font-size: 15px;
      color: #ffffff;
    }

    .zoom-hint {
      color: #7d90a8;
    }

    .zoom-actions {
      display: flex;
      align-items: center;
      gap: 14px;
    }
  }
}

.alert-tip {
  font-size: 12px;
  color: #98a6b8;
  padding-left: 80px;
  margin-top: -4px;
}

.snap-box {
  width: 100%;
  height: 180px;
  border-radius: 6px;
  background: #0a1626;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;

  img {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }

  .snap-fail {
    color: #98a6b8;
    font-size: 12px;
  }
}
</style>
