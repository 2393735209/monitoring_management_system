<template>
  <div class="overview">
    <!-- 页头 -->
    <div class="page-head">
      <div class="title-block">
        <div class="crumb">工作台 / 监控总览</div>
        <h2>监控总览</h2>
        <p class="sub">实时掌握今日考试与所有监控设备运行情况</p>
      </div>
      <div class="head-actions">
        <div class="date-chip">{{ todayText }}</div>
        <el-button type="primary" @click="goLive">
          <el-icon style="margin-right: 4px"><VideoCamera /></el-icon>进入实时监控
        </el-button>
      </div>
    </div>

    <!-- 横幅 -->
    <div class="banner">
      <div class="banner-main">
        <div class="badge"><i></i>考试进行中</div>
        <h3>今日 {{ overview.todaySessionCount }} 场考试，{{ overview.ongoingSessionCount }} 场正在进行</h3>
        <p class="desc">
          覆盖 {{ cells.length }} 个考场，共有 {{ overview.todayStudentCount }} 名考生在场，
          {{ overview.onlineCamera }}/{{ overview.totalCamera }} 台监控设备在线
        </p>
        <div class="metrics">
          <div class="metric">
            <b>{{ cells.length }}</b>
            <span>开放考场</span>
          </div>
          <div class="metric">
            <b>{{ overview.todayStudentCount }}</b>
            <span>在场考生</span>
          </div>
          <div class="metric">
            <b>{{ overview.onlineCamera }}/{{ overview.totalCamera }}</b>
            <span>在线设备</span>
          </div>
        </div>
      </div>
      <div class="banner-ring">
        <div class="ring">
          <span>{{ availability }}</span>
        </div>
        <p>系统可用率</p>
      </div>
    </div>

    <!-- 主体：实时监控 + 最新动态 -->
    <div class="body-grid">
      <div class="monitor-panel">
        <div class="section-head">
          <div>
            <h4>实时监控</h4>
            <p>{{ cells.length }} 个考场正在监控</p>
          </div>
          <a class="more-link" @click="goLive">查看全部 ›</a>
        </div>

        <div class="card-grid">
          <div
            v-for="cell in previewCells"
            :key="cell.examRoomId"
            class="video-card"
            @click="goLive"
          >
            <video
              :ref="el => setVideoRef(cell.examRoomId, el)"
              muted
              autoplay
              playsinline
            ></video>

            <span class="live-tag"><i></i>LIVE</span>
            <span class="cam-tag">CAM-{{ pad(streamNo(cell)) }}</span>

            <div class="card-foot">
              <b>{{ cell.roomCode }}</b>
              <span>{{ subjectText(cell) }}</span>
            </div>

            <div v-if="playErrors[cell.examRoomId]" class="card-error">
              {{ playErrors[cell.examRoomId] }}
            </div>
          </div>

          <div v-if="!cells.length" class="empty-tip">
            还没有启用的考场，去「考务管理 → 考场管理」里添加
          </div>
        </div>
      </div>

      <div class="activity-panel">
        <div class="panel-head">
          <h4>最新动态</h4>
          <span class="hint">实时更新</span>
        </div>

        <ul class="activity-list">
          <li v-for="(item, index) in activities" :key="index">
            <i class="dot" :class="item.type"></i>
            <div class="content">
              <b>{{ item.title }}</b>
              <p>{{ item.desc }}</p>
            </div>
            <span class="time">{{ item.time }}</span>
          </li>
          <li v-if="!activities.length" class="empty">暂无动态</li>
        </ul>

        <el-button class="more-btn" @click="goLive">查看全部动态</el-button>
      </div>
    </div>
  </div>
</template>

<script setup name="Index">
import { ref, reactive, computed, onMounted, onUnmounted, nextTick, getCurrentInstance } from 'vue'
import flvjs from 'flv.js'
import { getMonitorGrid, getMonitorOverview } from '@/api/monitor'

const { proxy } = getCurrentInstance()

const cells = ref([])
/** 总览页只铺 4 个卡片，第 5、6 个到实时监控页看 */
const previewCells = computed(() => cells.value.slice(0, 4))
const activities = ref([])
const overview = reactive({
  todaySessionCount: 0,
  ongoingSessionCount: 0,
  todayStudentCount: 0,
  onlineCamera: 0,
  totalCamera: 0
})
const playErrors = reactive({})

const videoEls = {}
const players = {}
const reconnectTimers = {}
let refreshTimer = null

const todayText = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric'
})

/** 可用率按在线设备占比估算，两个数字都没有时给 0 */
const availability = ref('—')

function pad(value) {
  return String(value || 0).padStart(2, '0')
}

/** CAM 编号取流名里的数字（cam5 -> 05），比数据库自增 id 直观 */
function streamNo(cell) {
  const match = String(cell.streamId || '').match(/\d+/)
  return match ? match[0] : cell.cameraId
}

/** 有场次就显示科目，已结束的补个标记，避免误以为还在考 */
function subjectText(cell) {
  if (!cell.subject) {
    return '暂无场次'
  }
  return cell.phase === 'FINISHED' ? cell.subject + '（已结束）' : cell.subject
}

function setVideoRef(roomId, el) {
  if (!el) {
    return
  }
  videoEls[roomId] = el
  ensurePlayer(roomId)
}

/** 幂等创建播放器，元素或 URL 没就绪就等下一轮 */
function ensurePlayer(roomId) {
  if (players[roomId]) {
    return
  }
  const el = videoEls[roomId]
  const cell = cells.value.find(item => item.examRoomId === roomId)
  if (!el || !cell || !cell.playUrl) {
    return
  }
  if (!flvjs.isSupported()) {
    playErrors[roomId] = '当前浏览器不支持 MSE，无法播放 FLV'
    return
  }
  const player = flvjs.createPlayer(
    { type: 'flv', url: cell.playUrl, isLive: true, hasAudio: false },
    { enableStashBuffer: true, stashInitialSize: 384, autoCleanupSourceBuffer: true }
  )
  player.attachMediaElement(el)
  player.load()
  try {
    player.play()
  } catch (e) {
    // 自动播放被拦时不阻塞其他卡片
  }
  player.on(flvjs.Events.ERROR, (type, detail) => {
    playErrors[roomId] = type + (detail ? ' / ' + detail : '')
    scheduleReconnect(roomId, cell)
  })
  player.on(flvjs.Events.MEDIA_INFO, () => {
    playErrors[roomId] = ''
  })
  players[roomId] = player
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
      // 忽略
    }
    delete players[roomId]
  }
  // 清空元素，释放浏览器解码器，避免切页面后新播放器抢不到资源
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

function scheduleReconnect(roomId, cell) {
  if (reconnectTimers[roomId]) {
    return
  }
  reconnectTimers[roomId] = setTimeout(() => {
    delete reconnectTimers[roomId]
    destroyPlayer(roomId)
    ensurePlayer(roomId)
  }, 3000)
}

async function loadData() {
  try {
    const [gridRes, overviewRes] = await Promise.all([getMonitorGrid(), getMonitorOverview()])
    cells.value = gridRes.data || []
    const data = overviewRes.data || {}
    Object.assign(overview, {
      todaySessionCount: data.todaySessionCount || 0,
      ongoingSessionCount: data.ongoingSessionCount || 0,
      todayStudentCount: data.todayStudentCount || 0,
      onlineCamera: data.onlineCamera || 0,
      totalCamera: data.totalCamera || 0
    })
    activities.value = data.activities || []

    const total = overview.totalCamera
    availability.value = total > 0 ? ((overview.onlineCamera / total) * 100).toFixed(1) + '%' : '—'

    await nextTick()
    cells.value.forEach(cell => ensurePlayer(cell.examRoomId))
  } catch (e) {
    proxy.$modal.msgError('总览数据加载失败')
  }
}

function goLive() {
  proxy.$router.push('/monitor-center/live')
}

onMounted(async () => {
  await loadData()
  refreshTimer = setInterval(loadData, 10000)
})

onUnmounted(() => {
  clearInterval(refreshTimer)
  Object.keys(reconnectTimers).forEach(key => clearTimeout(reconnectTimers[key]))
  Object.keys(players).forEach(destroyPlayer)
})
</script>

<style lang="scss" scoped>
.overview {
  min-height: calc(100vh - 50px);
  padding: 18px 20px 24px;
  box-sizing: border-box;
  background: #f5f7fa;
}

/* ---------- 页头 ---------- */
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  margin-bottom: 16px;

  .crumb {
    font-size: 12px;
    color: #98a6b8;
    margin-bottom: 8px;
  }

  h2 {
    margin: 0 0 6px;
    font-size: 22px;
    font-weight: 600;
    color: #1f2d3d;
  }

  .sub {
    margin: 0;
    font-size: 12px;
    color: #8492a6;
  }

  .head-actions {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .date-chip {
    height: 32px;
    line-height: 30px;
    padding: 0 14px;
    border: 1px solid #dcdfe6;
    border-radius: 4px;
    background: #ffffff;
    font-size: 13px;
    color: #606266;
  }
}

/* ---------- 横幅 ---------- */
.banner {
  position: relative;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 26px 30px;
  border-radius: 10px;
  color: #ffffff;
  overflow: hidden;
  background: radial-gradient(circle at 78% 30%, #1d4f8c 0%, #10315c 42%, #0b2545 100%);
  box-shadow: 0 4px 14px rgba(11, 37, 69, 0.18);

  .badge {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: #8fe3c4;
    background: rgba(32, 201, 151, 0.14);
    border-radius: 12px;
    padding: 3px 10px;

    i {
      width: 6px;
      height: 6px;
      border-radius: 50%;
      background: #20c997;
      animation: pulse 1.6s infinite;
    }
  }

  h3 {
    margin: 12px 0 8px;
    font-size: 20px;
    font-weight: 600;
  }

  .desc {
    margin: 0;
    font-size: 12px;
    color: rgba(255, 255, 255, 0.62);
  }

  .metrics {
    display: flex;
    gap: 46px;
    margin-top: 20px;

    .metric {
      display: flex;
      flex-direction: column;
      gap: 4px;

      b {
        font-size: 22px;
        font-weight: 600;
        letter-spacing: 0.5px;
      }

      span {
        font-size: 12px;
        color: rgba(255, 255, 255, 0.55);
      }
    }
  }

  .banner-ring {
    text-align: center;
    flex-shrink: 0;

    .ring {
      width: 104px;
      height: 104px;
      border-radius: 50%;
      border: 5px solid #20c997;
      display: flex;
      align-items: center;
      justify-content: center;
      background: rgba(255, 255, 255, 0.04);

      span {
        font-size: 18px;
        font-weight: 600;
      }
    }

    p {
      margin: 8px 0 0;
      font-size: 12px;
      color: rgba(255, 255, 255, 0.55);
    }
  }
}

@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.25;
  }
}

/* ---------- 主体 ---------- */
.body-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 16px;
  margin-top: 16px;
  align-items: start;
}

.monitor-panel {
  background: transparent;

  .section-head {
    display: flex;
    justify-content: space-between;
    align-items: flex-end;
    margin-bottom: 10px;

    h4 {
      margin: 0 0 4px;
      font-size: 15px;
      color: #1f2d3d;
    }

    p {
      margin: 0;
      font-size: 12px;
      color: #8492a6;
    }

    .more-link {
      font-size: 12px;
      color: #5b6b7f;
      cursor: pointer;

      &:hover {
        color: #146cd9;
      }
    }
  }
}

.card-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.video-card {
  position: relative;
  height: 168px;
  border-radius: 8px;
  overflow: hidden;
  background: #0a1626;
  cursor: pointer;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.12);
  transition: transform 0.2s, box-shadow 0.2s;

  &:hover {
    transform: translateY(-2px);
    box-shadow: 0 6px 16px rgba(0, 0, 0, 0.18);
  }

  video {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
    background: #000;
  }

  .live-tag {
    position: absolute;
    top: 8px;
    left: 8px;
    display: inline-flex;
    align-items: center;
    gap: 4px;
    font-size: 11px;
    color: #ffffff;
    background: #ff5c46;
    border-radius: 3px;
    padding: 1px 6px;

    i {
      width: 5px;
      height: 5px;
      border-radius: 50%;
      background: #ffffff;
      animation: pulse 1.4s infinite;
    }
  }

  .cam-tag {
    position: absolute;
    top: 8px;
    right: 8px;
    font-size: 11px;
    color: #dfe7f0;
    background: rgba(0, 0, 0, 0.45);
    border-radius: 3px;
    padding: 1px 6px;
  }

  .card-foot {
    position: absolute;
    left: 0;
    right: 0;
    bottom: 0;
    padding: 22px 10px 8px;
    display: flex;
    justify-content: space-between;
    align-items: baseline;
    background: linear-gradient(0deg, rgba(0, 0, 0, 0.78) 0%, rgba(0, 0, 0, 0) 100%);

    b {
      color: #ffffff;
      font-size: 13px;
      font-weight: 600;
    }

    span {
      color: rgba(255, 255, 255, 0.72);
      font-size: 11px;
    }
  }

  .card-error {
    position: absolute;
    left: 8px;
    right: 8px;
    bottom: 40px;
    padding: 4px 8px;
    border-radius: 4px;
    background: rgba(0, 0, 0, 0.7);
    color: #ff8a7a;
    font-size: 11px;
    line-height: 1.4;
    word-break: break-all;
  }
}

.empty-tip {
  grid-column: 1 / -1;
  height: 168px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #98a6b8;
  font-size: 13px;
  background: #ffffff;
  border-radius: 8px;
  border: 1px dashed #dcdfe6;
}

/* ---------- 动态面板 ---------- */
.activity-panel {
  background: #ffffff;
  border-radius: 8px;
  padding: 16px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);

  .panel-head {
    display: flex;
    justify-content: space-between;
    align-items: baseline;
    margin-bottom: 12px;

    h4 {
      margin: 0;
      font-size: 15px;
      color: #1f2d3d;
    }

    .hint {
      font-size: 11px;
      color: #98a6b8;
    }
  }
}

.activity-list {
  list-style: none;
  margin: 0;
  padding: 0;

  li {
    display: flex;
    align-items: flex-start;
    gap: 10px;
    padding: 10px 0;
    border-bottom: 1px solid #f0f2f5;

    &:last-child {
      border-bottom: none;
    }

    .dot {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      margin-top: 6px;
      flex-shrink: 0;

      &.record {
        background: #146cd9;
      }

      &.alert {
        background: #ff5c46;
      }

      &.other {
        background: #20c997;
      }
    }

    .content {
      flex: 1;
      min-width: 0;

      b {
        display: block;
        font-size: 13px;
        color: #1f2d3d;
        font-weight: 500;
        margin-bottom: 2px;
      }

      p {
        margin: 0;
        font-size: 11px;
        color: #8492a6;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
    }

    .time {
      font-size: 11px;
      color: #b0bcc9;
      flex-shrink: 0;
    }

    &.empty {
      justify-content: center;
      color: #98a6b8;
      font-size: 12px;
    }
  }
}

.more-btn {
  width: 100%;
  margin-top: 12px;
  background: #f5f7fa;
  border-color: #e4e8ee;
  color: #5b6b7f;

  &:hover {
    background: #eef2f7;
    border-color: #d5dbe3;
    color: #146cd9;
  }
}

@media (max-width: 1200px) {
  .body-grid {
    grid-template-columns: 1fr;
  }
}
</style>
