-- ============================================================
-- match-service 初始化建表（docs/match-service-prd-tech.md §7.2）
-- Flyway history 表: flyway_history_match (application.yml 中配置)
-- 时区: 全部 TIMESTAMPTZ，应用层 SET TIME ZONE 'UTC'
-- 主键: 雪花 ID（应用层 SnowflakeIdGenerator 生成）
-- 逻辑删除: deleted SMALLINT 0/1（与 MyBatis-Plus @TableLogic 全局配置一致）
--
-- 说明:
--   - 配额只在 Redis HASH 存储（ling:match:quota:<user_id>:<yyyymmdd>），无 PG 表
--   - D0/D1 队列只在 Redis LIST 存储（ling:match:feed:<user_id>），无 PG 表
--   - DH 延迟匹配走进程内 TaskScheduler，无 PG 表
-- ============================================================

-- ------------------------------------------------------------
-- 1. user_swipe_history — 划卡历史（幂等 + 召回过滤唯一权威源）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_swipe_history
(
    id               BIGINT      PRIMARY KEY,
    user_id          BIGINT      NOT NULL,
    target_user_id   BIGINT      NOT NULL,
    target_user_type SMALLINT    NOT NULL,
    direction        SMALLINT    NOT NULL,
    swiped_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT    NOT NULL DEFAULT 0,
    UNIQUE (user_id, target_user_id)
);

COMMENT ON TABLE user_swipe_history IS '划卡历史，同 (user, target) 全局一条（幂等兜底）';
COMMENT ON COLUMN user_swipe_history.target_user_type IS '1=BH 2=DH';
COMMENT ON COLUMN user_swipe_history.direction        IS '1=LEFT 2=RIGHT 3=SUPER_HI';
COMMENT ON COLUMN user_swipe_history.swiped_at        IS '划卡时间（UTC）';

CREATE INDEX IF NOT EXISTS idx_swipe_user_time
    ON user_swipe_history (user_id, swiped_at DESC);
-- mutual_like_bonus 反查"对方是否右划过我"用
CREATE INDEX IF NOT EXISTS idx_swipe_target_dir
    ON user_swipe_history (target_user_id, direction) WHERE deleted = 0;

-- ------------------------------------------------------------
-- 2. match — 匹配关系（主键序保证 (a,b) 与 (b,a) 视为同一）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS match
(
    id           BIGINT      PRIMARY KEY,
    user_id_low  BIGINT      NOT NULL,
    user_id_high BIGINT      NOT NULL,
    matched_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    source       VARCHAR(30) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted      SMALLINT    NOT NULL DEFAULT 0,
    UNIQUE (user_id_low, user_id_high)
);

COMMENT ON TABLE match IS '匹配关系表';
COMMENT ON COLUMN match.user_id_low  IS 'min(uid1, uid2)';
COMMENT ON COLUMN match.user_id_high IS 'max(uid1, uid2)';
COMMENT ON COLUMN match.source       IS '入口动作维度：SWIPE_MATCH / SWIPE_SUPER_HI（BH/DH 由 user_id 反查 user_type，不冗余）';

CREATE INDEX IF NOT EXISTS idx_match_low_time  ON match (user_id_low,  matched_at DESC);
CREATE INDEX IF NOT EXISTS idx_match_high_time ON match (user_id_high, matched_at DESC);

-- ------------------------------------------------------------
-- 3. match_outbox — match 远程副作用失败 retry
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS match_outbox
(
    id            BIGINT      PRIMARY KEY,
    match_id      BIGINT      NOT NULL,
    action        VARCHAR(40) NOT NULL,
    payload_json  JSONB       NOT NULL,
    attempts      INT         NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ NOT NULL,
    status        VARCHAR(20) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       SMALLINT    NOT NULL DEFAULT 0
);

COMMENT ON TABLE match_outbox IS 'match 副作用 outbox：ENSURE_CONVERSATION | SYSTEM_MSG | DH_OPENING';
COMMENT ON COLUMN match_outbox.status IS 'PENDING | DONE | DEAD';

CREATE INDEX IF NOT EXISTS idx_outbox_status_retry
    ON match_outbox (status, next_retry_at) WHERE deleted = 0;

-- ------------------------------------------------------------
-- 4. like_record — 单向未回应的喜欢（真人右划单向 + DH 计划）
--    一旦触发 match，createMatch 同事务 DELETE 双向 like_record
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS like_record
(
    id             BIGINT       PRIMARY KEY,
    from_user_id   BIGINT       NOT NULL,
    to_user_id     BIGINT       NOT NULL,
    from_user_type SMALLINT     NOT NULL,
    source         SMALLINT     NOT NULL,
    like_content   VARCHAR(200),
    liked_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT     NOT NULL DEFAULT 0,
    UNIQUE (from_user_id, to_user_id)
);

COMMENT ON TABLE like_record IS '单向喜欢记录（SUPER_HI / 互划即时 match 不落此表）';
COMMENT ON COLUMN like_record.from_user_type IS '1=BH 2=DH';
COMMENT ON COLUMN like_record.source         IS '1=SWIPE_RIGHT 2=DH_PLAN_ONLINE 3=DH_PLAN_OFFLINE';
COMMENT ON COLUMN like_record.like_content   IS 'DH 任务携带的文案；真人 swipe 为 NULL';

CREATE INDEX IF NOT EXISTS idx_like_to_user_time
    ON like_record (to_user_id, liked_at DESC) WHERE deleted = 0;
-- 24h DH 上限查询用
CREATE INDEX IF NOT EXISTS idx_like_to_user_type
    ON like_record (to_user_id, from_user_type, liked_at DESC) WHERE deleted = 0;

-- ------------------------------------------------------------
-- 5. visit_record — 访问记录（真人主页访问 + DH 计划）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS visit_record
(
    id             BIGINT      PRIMARY KEY,
    from_user_id   BIGINT      NOT NULL,
    to_user_id     BIGINT      NOT NULL,
    from_user_type SMALLINT    NOT NULL,
    source         SMALLINT    NOT NULL,
    visit_count    INT         NOT NULL DEFAULT 1,
    visited_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT    NOT NULL DEFAULT 0,
    UNIQUE (from_user_id, to_user_id)
);

COMMENT ON TABLE visit_record IS '主页访问记录，同 (visitor, visitee) UPSERT 累加 visit_count';
COMMENT ON COLUMN visit_record.from_user_type IS '1=BH 2=DH';
COMMENT ON COLUMN visit_record.source         IS '1=PROFILE_VIEW 2=DH_PLAN_ONLINE 3=DH_PLAN_OFFLINE';

CREATE INDEX IF NOT EXISTS idx_visit_to_user_time
    ON visit_record (to_user_id, visited_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_visit_to_user_type
    ON visit_record (to_user_id, from_user_type, visited_at DESC) WHERE deleted = 0;

-- ------------------------------------------------------------
-- 6. dh_interaction_task — DH 模拟互动任务
--    短生命周期：generator 写、executor 读+硬删；无 deleted 列
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS dh_interaction_task
(
    id           BIGINT       PRIMARY KEY,
    from_user_id BIGINT       NOT NULL,
    to_user_id   BIGINT       NOT NULL,
    action       SMALLINT     NOT NULL,
    scene        SMALLINT     NOT NULL,
    execute_time TIMESTAMPTZ  NOT NULL,
    like_content VARCHAR(200),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE dh_interaction_task IS 'DH 模拟 like/visit 任务，执行后硬删';
COMMENT ON COLUMN dh_interaction_task.from_user_id IS 'DH user_id（发起方）';
COMMENT ON COLUMN dh_interaction_task.to_user_id   IS '真人 user_id（接收方）';
COMMENT ON COLUMN dh_interaction_task.action       IS '1=LIKE 2=VISIT';
COMMENT ON COLUMN dh_interaction_task.scene        IS '1=ONLINE 2=OFFLINE';
COMMENT ON COLUMN dh_interaction_task.execute_time IS '计划执行时刻；executor 扫 WHERE execute_time <= now()';

-- executor 扫表用
CREATE INDEX IF NOT EXISTS idx_dh_task_execute_time
    ON dh_interaction_task (execute_time);
-- generator 去重查询用
CREATE INDEX IF NOT EXISTS idx_dh_task_to_user_scene
    ON dh_interaction_task (to_user_id, scene);
