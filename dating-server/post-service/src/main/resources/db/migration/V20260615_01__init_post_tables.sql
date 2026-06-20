-- ============================================================
-- post-service 初始化建表
-- Flyway history 表: flyway_history_post (application.yml 中配置)
-- 时区: 全部 TIMESTAMPTZ，应用层 SET TIME ZONE 'UTC'
-- ============================================================

-- ------------------------------------------------------------
-- 1. posts — 帖子主表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS posts
(
    id         BIGSERIAL     PRIMARY KEY,
    post_id    BIGINT        NOT NULL,
    user_id    BIGINT        NOT NULL,
    content    VARCHAR(1024) NOT NULL,
    status     SMALLINT      NOT NULL DEFAULT 1,
    deleted    SMALLINT      NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE posts IS '帖子主表';
COMMENT ON COLUMN posts.id         IS '内部物理主键，不对外暴露';
COMMENT ON COLUMN posts.post_id    IS '业务主键，雪花 ID，跨库稳定唯一';
COMMENT ON COLUMN posts.user_id    IS '发帖人 user_id';
COMMENT ON COLUMN posts.content    IS '帖子文本，最大 1024 字符';
COMMENT ON COLUMN posts.status     IS '帖子状态：0=已删 1=正常 2=审核中';
COMMENT ON COLUMN posts.deleted    IS '逻辑删除标志：0=正常 1=已删';
COMMENT ON COLUMN posts.created_at IS '发帖时间（UTC）';
COMMENT ON COLUMN posts.updated_at IS '最后更新时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_posts_post_id
    ON posts (post_id);

CREATE INDEX IF NOT EXISTS idx_posts_user_id_created_at
    ON posts (user_id, created_at DESC);

-- ------------------------------------------------------------
-- 2. post_images — 帖子图片
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS post_images
(
    post_id    BIGINT       NOT NULL,
    sort_order SMALLINT     NOT NULL,
    image_key  VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (post_id, sort_order)
);

COMMENT ON TABLE post_images IS '帖子图片表，每帖最多 9 张';
COMMENT ON COLUMN post_images.post_id    IS '所属帖子业务主键';
COMMENT ON COLUMN post_images.sort_order IS '图片排序序号，范围 0..8';
COMMENT ON COLUMN post_images.image_key  IS '对象存储 key（格式 post-image/{uid}/{yyyymm}/{uuid}.{ext}），不存 URL';
COMMENT ON COLUMN post_images.created_at IS '上传时间（UTC）';

-- ------------------------------------------------------------
-- 3. post_stats — 计数底座
-- 实时值 = 底座 + Redis 增量（<name>:post:stat:incr:{post_id}:likes/comments）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS post_stats
(
    post_id       BIGINT      NOT NULL PRIMARY KEY,
    like_count    INT         NOT NULL DEFAULT 0,
    comment_count INT         NOT NULL DEFAULT 0,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE post_stats IS '帖子计数底座，只存已刷盘部分；实时值需加 Redis 增量';
COMMENT ON COLUMN post_stats.post_id       IS '帖子业务主键';
COMMENT ON COLUMN post_stats.like_count    IS '已刷盘点赞数，实时值 = 此值 + Redis incr';
COMMENT ON COLUMN post_stats.comment_count IS '已刷盘评论数，实时值 = 此值 + Redis incr';
COMMENT ON COLUMN post_stats.updated_at    IS '最后刷盘时间（UTC）';

CREATE INDEX IF NOT EXISTS idx_post_stats_like_count
    ON post_stats (like_count DESC);

CREATE INDEX IF NOT EXISTS idx_post_stats_comment_count
    ON post_stats (comment_count DESC);

-- ------------------------------------------------------------
-- 4. post_likes — 点赞幂等记录
-- 取消点赞走 UPDATE status=0，不 DELETE，再次点赞复用同一行
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS post_likes
(
    user_id    BIGINT      NOT NULL,
    post_id    BIGINT      NOT NULL,
    status     SMALLINT    NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, post_id)
);

COMMENT ON TABLE post_likes IS '点赞幂等记录，联合主键防重复；取消点赞 UPDATE status=0 而非 DELETE';
COMMENT ON COLUMN post_likes.user_id    IS '点赞人 user_id';
COMMENT ON COLUMN post_likes.post_id    IS '被点赞帖子业务主键';
COMMENT ON COLUMN post_likes.status     IS '点赞状态：1=已赞 0=已取消';
COMMENT ON COLUMN post_likes.created_at IS '首次点赞时间（UTC）';
COMMENT ON COLUMN post_likes.updated_at IS '最后操作时间（UTC）';

-- 反查「谁赞了这帖」，Partial Index 只索引有效赞，省空间
CREATE INDEX IF NOT EXISTS idx_post_likes_post_id_active
    ON post_likes (post_id)
    WHERE status = 1;

-- ------------------------------------------------------------
-- 5. post_comments — 评论（预留楼中楼字段，初期全填 0）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS post_comments
(
    id               BIGSERIAL    PRIMARY KEY,
    comment_id       BIGINT       NOT NULL,
    post_id          BIGINT       NOT NULL,
    user_id          BIGINT       NOT NULL,
    root_id          BIGINT       NOT NULL DEFAULT 0,
    parent_id        BIGINT       NOT NULL DEFAULT 0,
    reply_to_user_id BIGINT       NOT NULL DEFAULT 0,
    content          VARCHAR(512) NOT NULL,
    status           SMALLINT     NOT NULL DEFAULT 1,
    deleted          SMALLINT     NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE post_comments IS '帖子评论表，root_id/parent_id 预留楼中楼，初期均为 0';
COMMENT ON COLUMN post_comments.id               IS '内部物理主键，不对外暴露';
COMMENT ON COLUMN post_comments.comment_id       IS '业务主键，对外暴露；简单场景可与 id 等值';
COMMENT ON COLUMN post_comments.post_id          IS '所属帖子业务主键';
COMMENT ON COLUMN post_comments.user_id          IS '评论人 user_id';
COMMENT ON COLUMN post_comments.root_id          IS '根评论 ID；自身是根评论则为 0';
COMMENT ON COLUMN post_comments.parent_id        IS '直接父评论 ID；一级评论为 0';
COMMENT ON COLUMN post_comments.reply_to_user_id IS '被回复人 user_id；一级评论为 0';
COMMENT ON COLUMN post_comments.content          IS '评论内容，最大 512 字符';
COMMENT ON COLUMN post_comments.status           IS '评论状态：1=正常 0=已删';
COMMENT ON COLUMN post_comments.deleted          IS '逻辑删除标志：0=正常 1=已删';
COMMENT ON COLUMN post_comments.created_at       IS '评论时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_post_comments_comment_id
    ON post_comments (comment_id);

-- 一级评论分页（root_id = 0）
CREATE INDEX IF NOT EXISTS idx_post_comments_post_root_created
    ON post_comments (post_id, root_id, created_at DESC);

-- 楼中楼按时间正序展开（升级楼中楼时无需改表）
CREATE INDEX IF NOT EXISTS idx_post_comments_root_created
    ON post_comments (root_id, created_at ASC);

-- ------------------------------------------------------------
-- 6. shedlock — 多实例定时任务互斥（ShedLock JDBC Provider）
-- 单实例开发时此表不会被写入，可安全保留
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS shedlock
(
    name       VARCHAR(64)  NOT NULL PRIMARY KEY,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);

COMMENT ON TABLE shedlock IS 'ShedLock 分布式 Job 互斥锁，多实例部署时防 LikeFlushJob/CommentFlushJob/FeedScoreJob 重复执行';
COMMENT ON COLUMN shedlock.name       IS 'Job 名称，对应 @SchedulerLock(name=...)';
COMMENT ON COLUMN shedlock.lock_until IS '锁过期时间；进程崩溃后超过此时间锁自动失效（UTC）';
COMMENT ON COLUMN shedlock.locked_at  IS '加锁时间（UTC）';
COMMENT ON COLUMN shedlock.locked_by  IS '持锁实例标识（hostname:pid）';
