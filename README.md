# 基于 Web 的考场监控视频管理系统

本科毕业设计项目。面向学校考务场景，把考场的视频资源统一接入、实时巡视、录像回溯、异常留证串成一条完整链路。

> 本项目不做 AI 行为识别。唯一的 AI 功能是「考场在座人数统计」——用 YOLO 检测画面里的人并计数，不做行为分类。
> 技术核心是视频流的 **接入 → 分发 → 录制 → 回溯** 这条工程链路。

---

## 功能模块

| 模块 | 说明 |
|---|---|
| 监控总览 | 今日考试数、在场人数、设备在线率、实时画面缩略卡、最新动态 |
| 实时监控 | 六宫格视频墙，可单路开始/停止录制、可现场上报异常 |
| 视频管理 | 录制中（LIVE）与已完成录像统一列表，点开才播放 |
| 归档中心 | 按考试分组 / 按录像列表两种视图，支持回放、下载、删除 |
| 异常记录 | 人工上报（打开即截图 + 危险程度分级）、处理闭环 |
| 考场管理 | 楼栋 → 教室 → 考场 三级维护 |
| 设备管理 | 摄像头 CRUD，自动拉流代理，在线状态检测 |
| 考试场次 | 场次维护 + 五阶段流转（待考 → 发卷 → 考试中 → 收卷 → 结束） |

### 几个关键设计

- **录制由考试阶段驱动**：场次切到「考试中」，该考场所有摄像头自动开录；切到「收卷」，自动停录并归档。监控页的手动按钮只作补录用。
- **异常上报先截图后提交**：打开弹窗立即截一帧显示出来，巡考员确认画面无误再提交，存证图与所见画面完全一致。
- **归档按考试聚合**：一场考试覆盖多个考场，归档页一行是一场考试，展开看各考场明细。
- **双通道播放**：录制中走 HTTP-FLV 实时流，已完成走 MP4 静态文件（支持 Range 拖动）。

---

## 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Spring Boot 3.5 + Java 17 |
| ORM | MyBatis-Plus 3.5（业务表用 `BaseMapper`，不写 XML） |
| 数据库 | MySQL 8.0（库名 `exam_monitor`，`utf8mb4_general_ci`） |
| 缓存 | Redis（Docker 容器，仅存若依的登录 token 与验证码） |
| 权限框架 | RuoYi-Vue（`springboot3` 分支）+ RuoYi-Vue3 前端 |
| 前端 | Vue 3.4 + Element Plus 2.7 + Vite 5 |
| 流媒体 | ZLMediaKit（独立进程，只通过 HTTP API 调用） |
| 播放器 | flv.js（HTTP-FLV） |
| 造流 | FFmpeg 命令行 |
| 人数统计 | yolo11n.onnx + onnxruntime（Python） |

端口约定：**ZLMediaKit 占 8080，后端 8888，前端 1024**。

---

## 目录结构

```
monitoring_management_system_project/
├── backend/                 Spring Boot 后端（若依多模块）
│   ├── ruoyi-admin/         启动类 + Controller
│   ├── ruoyi-system/        domain / mapper / service
│   ├── ruoyi-framework/     安全、Redis、静态资源映射、定时任务开关
│   ├── ruoyi-common/        工具与基类
│   └── sql/                 建表脚本
├── frontend/                Vue 3 前端
│   └── src/
│       ├── api/exam/        业务接口封装
│       ├── views/exam/      考场/设备/场次/归档/异常页面
│       └── views/monitor/   实时监控、视频管理
├── tools/                   ★ 未入库，见下一节
├── doc/                     设计与环境文档
├── logs/                    运行日志（不入库）
└── README.md
```

---

## 依赖的本地资源

`tools/` 目录约 **2GB**，包含二进制与视频素材，已加入 `.gitignore`，需要单独准备：

```
tools/
├── ZLMediaKit/             流媒体服务（含 config.ini）
│   └── www/record/         ZLM 的临时录像目录
├── ffmpeg/                 FFmpeg（含 ffmpeg.exe / ffprobe.exe）
├── media/                  考场视频素材
│   ├── exam1_live.mp4 ~ exam6_live.mp4    推流用（1 秒 GOP、无 B 帧）
│   └── exam1.mp4 ~ exam6.mp4              原始素材
├── maven/                  Maven 3.9.16（可选，用系统装的也行）
├── 1-启动流媒体服务.bat
└── 4-推流四路考场.bat
```

> 素材必须用 `*_live.mp4` 推流。原始素材是点播格式（5 秒关键帧 + B 帧），直接推成直播会导致播放器频繁等关键帧、画面一直转圈。

---

## 快速开始

### 1. 环境要求

- JDK 17
- Maven 3.9+
- Node.js 18+
- MySQL 8.0
- Docker（只用来跑 Redis）
- Python 3.10+（仅人数统计需要）

### 2. 准备数据库

```bash
mysql -u root -p -e "CREATE DATABASE exam_monitor DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
mysql -u root -p exam_monitor < backend/sql/ry_20261117.sql      # 若依基础表
mysql -u root -p exam_monitor < backend/sql/exam_business.sql    # 8 张业务表
```

### 3. 启动 Redis

```bash
docker run -d --name exam-redis -p 6379:6379 redis:7-alpine
```

### 4. 改配置

`backend/ruoyi-admin/src/main/resources/application-druid.yml`：

```yaml
url: jdbc:mysql://localhost:3306/exam_monitor?useUnicode=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai
username: root
password: 你的密码
```

`application.yml` 下半部分的业务配置：

```yaml
record:
  root-path: D:/exam-record        # 录像归档根目录
zlm:
  secret: 你的ZLMediaKit密钥
  http-host: 127.0.0.1
  http-port: 8080
  record-root: 项目绝对路径/tools/ZLMediaKit/www/record
ffmpeg:
  path: 项目绝对路径/tools/ffmpeg/.../bin/ffmpeg.exe
```

### 5. 启动顺序

```bash
# ① Redis
docker start exam-redis

# ② ZLMediaKit
tools/1-启动流媒体服务.bat

# ③ 推流（6 路）
tools/4-推流四路考场.bat

# ④ 后端
cd backend && mvn -DskipTests package
java -jar ruoyi-admin/target/ruoyi-admin.jar

# ⑤ 前端
cd frontend && npm install && npm run dev

# ⑥ 人数统计（可选）
tools/yolo 目录下用 Python 跑 count_person.py
```

访问 **http://localhost:1024**，默认账号 `admin` / `admin123`。

### 6. 人数统计（可选）

```bash
pip install onnxruntime opencv-python pymysql numpy
python tools/yolo/count_person.py           # 常驻，每 30 秒一轮
python tools/yolo/count_person.py --once    # 只跑一轮
```

模型文件 `tools/yolo/yolo11n.onnx`（约 10MB）需单独下载，来源为 Ultralytics 官方 release。

---

## 数据库

8 张业务表：

| 表 | 说明 |
|---|---|
| `building` | 楼栋 |
| `classroom` | 教室 |
| `exam_room` | 考场 |
| `camera` | 摄像头（`proxy_key` 区分拉流代理与外部直推） |
| `exam_session` | 考试场次（含五阶段状态机、考试名称） |
| `record_session` | 录制会话（`file_path` 只存相对路径） |
| `alert_record` | 异常记录（类型 + 危险程度 + 截图） |
| `occupancy_stat` | 在座人数统计（由 Python 脚本写入） |

权限、菜单、字典复用若依自带的 `sys_*` 表。

---

## 已知限制

- 视频源为本地素材循环推流模拟，非真实考场摄像头接入。
- 未实现 GB28181 / ONVIF 协议接入。
- 未实现 AI 行为识别（样本、算力、精度均不具备条件）。
- 座位标定映射、按场次定时自动录制仅在设计文档中描述，未落地。

---

## 文档

`doc/` 目录下：

- `考场监控视频管理系统-项目开工说明.md` —— 完整设计说明与决策记录
- `环境与接口备忘.md` —— 环境参数、ZLM 接口实测结果、踩坑记录
