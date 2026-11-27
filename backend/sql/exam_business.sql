-- =============================================================
-- 考场监控视频管理系统 · 8 张业务表
-- 数据库：exam_monitor    字符集：utf8mb4 / utf8mb4_general_ci
-- 说明：每张表都写了 COMMENT，字段也都有注释（论文和代码生成器都要用）
-- =============================================================

DROP TABLE IF EXISTS building;
CREATE TABLE building (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  name        VARCHAR(50)  NOT NULL                COMMENT '楼栋名称，如 教学楼A',
  campus      VARCHAR(50)  DEFAULT NULL            COMMENT '校区',
  remark      VARCHAR(200) DEFAULT NULL            COMMENT '备注',
  create_time DATETIME     DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='楼栋';

DROP TABLE IF EXISTS classroom;
CREATE TABLE classroom (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  building_id BIGINT      NOT NULL                COMMENT '所属楼栋 building.id',
  room_no     VARCHAR(20) NOT NULL                COMMENT '房间号，如 301',
  floor       INT         DEFAULT NULL            COMMENT '楼层',
  capacity    INT         DEFAULT NULL            COMMENT '座位数',
  create_time DATETIME    DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_classroom_building (building_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='教室';

DROP TABLE IF EXISTS exam_room;
CREATE TABLE exam_room (
  id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  classroom_id BIGINT      NOT NULL                COMMENT '所属教室 classroom.id',
  room_code    VARCHAR(20) NOT NULL                COMMENT '考场编号，如 A101',
  seat_count   INT         DEFAULT 0               COMMENT '座位数，用于计算在座率',
  status       TINYINT     DEFAULT 1               COMMENT '状态：0停用 1启用',
  create_time  DATETIME    DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_exam_room_code (room_code),
  KEY idx_exam_room_classroom (classroom_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='考场';

DROP TABLE IF EXISTS camera;
CREATE TABLE camera (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  exam_room_id  BIGINT       NOT NULL                COMMENT '所属考场 exam_room.id',
  device_name   VARCHAR(50)  NOT NULL                COMMENT '设备名称',
  rtsp_url      VARCHAR(255) NOT NULL                COMMENT '视频源地址，统一接入的唯一入口',
  stream_id     VARCHAR(50)  NOT NULL                COMMENT 'ZLMediaKit 流名，如 cam1',
  proxy_key     VARCHAR(64)  DEFAULT NULL            COMMENT 'addStreamProxy 返回的 key；为空表示该流由外部直推',
  online_status TINYINT      DEFAULT 0               COMMENT '在线状态：0离线 1在线',
  create_time   DATETIME     DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_camera_stream (stream_id),
  KEY idx_camera_room (exam_room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='摄像头';

DROP TABLE IF EXISTS exam_session;
CREATE TABLE exam_session (
  id                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  exam_room_id      BIGINT      NOT NULL                COMMENT '所属考场 exam_room.id',
  subject           VARCHAR(50) DEFAULT NULL            COMMENT '考试科目',
  phase             VARCHAR(20) DEFAULT 'PENDING'       COMMENT '阶段：PENDING/DISTRIBUTING/IN_PROGRESS/COLLECTING/FINISHED',
  phase_change_time DATETIME    DEFAULT NULL            COMMENT '阶段切换时间',
  plan_start        DATETIME    DEFAULT NULL            COMMENT '计划开始时间',
  plan_end          DATETIME    DEFAULT NULL            COMMENT '计划结束时间',
  create_time       DATETIME    DEFAULT NULL            COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_session_room_start (exam_room_id, plan_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='考试场次';

DROP TABLE IF EXISTS record_session;
CREATE TABLE record_session (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  camera_id    BIGINT       NOT NULL                COMMENT '摄像头 camera.id',
  exam_room_id BIGINT       NOT NULL                COMMENT '冗余考场ID，便于按考场查询',
  session_id   BIGINT       DEFAULT NULL            COMMENT '关联考试场次，可空',
  start_time   DATETIME     NOT NULL                COMMENT '录制开始时间，时长的唯一依据',
  end_time     DATETIME     DEFAULT NULL            COMMENT '结束时间，录制中为 NULL',
  duration_sec INT          DEFAULT NULL            COMMENT '时长秒数，仅停止录制时写入一次',
  file_path    VARCHAR(255) DEFAULT NULL            COMMENT '录像相对路径，如 /2026/11/24/A101/0900_0915.mp4',
  thumb_path   VARCHAR(255) DEFAULT NULL            COMMENT '缩略图相对路径',
  file_size    BIGINT       DEFAULT NULL            COMMENT '文件大小，停止时写入',
  status       VARCHAR(20)  DEFAULT 'RECORDING'     COMMENT '状态：RECORDING/COMPLETED',
  trigger_type VARCHAR(20)  DEFAULT 'MANUAL'        COMMENT '触发方式：MANUAL/SCHEDULE',
  PRIMARY KEY (id),
  KEY idx_record_room_start (exam_room_id, start_time),
  KEY idx_record_camera (camera_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='录制会话';

DROP TABLE IF EXISTS alert_record;
CREATE TABLE alert_record (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  exam_room_id  BIGINT       NOT NULL                COMMENT '考场 exam_room.id',
  camera_id     BIGINT       DEFAULT NULL            COMMENT '摄像头 camera.id，可空',
  session_id    BIGINT       DEFAULT NULL            COMMENT '关联考试场次，可空',
  alert_type    VARCHAR(30)  NOT NULL                COMMENT '类型：OFFLINE设备离线/SIGNAL画面异常/TALK交头接耳/LEAVE离座走动/OTHER其他',
  alert_time    DATETIME     NOT NULL                COMMENT '异常发生时间',
  description   VARCHAR(255) DEFAULT NULL            COMMENT '备注',
  snapshot_path VARCHAR(255) DEFAULT NULL            COMMENT '截图相对路径，可为空',
  status        TINYINT      DEFAULT 0               COMMENT '处理状态：0未处理 1已处理',
  handler       VARCHAR(50)  DEFAULT NULL            COMMENT '处理人',
  handle_time   DATETIME     DEFAULT NULL            COMMENT '处理时间',
  PRIMARY KEY (id),
  KEY idx_alert_room_time (exam_room_id, alert_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='异常记录';

DROP TABLE IF EXISTS occupancy_stat;
CREATE TABLE occupancy_stat (
  id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  exam_room_id   BIGINT      NOT NULL                COMMENT '考场 exam_room.id',
  session_id     BIGINT      DEFAULT NULL            COMMENT '关联考试场次，可空',
  stat_time      DATETIME    NOT NULL                COMMENT '统计时刻',
  person_count   INT         DEFAULT 0               COMMENT '检测到的人数',
  seat_count     INT         DEFAULT 0               COMMENT '座位总数快照',
  occupancy_rate DECIMAL(5,2) DEFAULT 0.00           COMMENT '在座率百分比 = person_count/seat_count*100',
  PRIMARY KEY (id),
  KEY idx_occ_room_time (exam_room_id, stat_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='在座统计';
