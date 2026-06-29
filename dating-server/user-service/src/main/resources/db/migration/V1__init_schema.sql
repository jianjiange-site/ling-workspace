-- ============================================================
-- user-service 初始化建表（V1，design §1 数据模型 5 张表）
-- Flyway history 表: flyway_history_user (application.yml 中配置)
-- 时区: 全部 TIMESTAMPTZ，连接 session SET TIME ZONE 'UTC'（红线 5）
-- 说明: user_info.id 即对外 userId；其余表以 user_id BIGINT 引用，禁外键 JOIN（红线 2）
-- ============================================================

-- ------------------------------------------------------------
-- 1. user_info — 主资料（含 last_open_at）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_info
(
    id                BIGSERIAL    PRIMARY KEY,
    app_name          VARCHAR(32)  NOT NULL,
    pending           BOOLEAN      NOT NULL DEFAULT TRUE,
    nickname          VARCHAR(64)  NOT NULL DEFAULT '',
    gender            SMALLINT     NOT NULL DEFAULT 0,
    birthday          DATE,
    age               SMALLINT,
    preferred_location VARCHAR(128),
    bio               VARCHAR(500),
    profession        VARCHAR(128),
    education         VARCHAR(128),
    height            SMALLINT,
    phone_number      VARCHAR(32),
    email             VARCHAR(128),
    custom_avatar     JSONB,
    regulation_status SMALLINT     NOT NULL DEFAULT 0,
    last_open_at      TIMESTAMPTZ,
    deleted           SMALLINT     NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE user_info IS '用户主资料表，id 即对外 userId';
COMMENT ON COLUMN user_info.id                 IS '用户ID，对外暴露的业务主键（BIGSERIAL）';
COMMENT ON COLUMN user_info.app_name           IS '注册来源 App（运营维度，AppName 枚举）';
COMMENT ON COLUMN user_info.pending            IS 'placeholder 未补齐资料标志：true=待 onboarding';
COMMENT ON COLUMN user_info.nickname           IS '昵称，≤64；placeholder 默认 User_{id}';
COMMENT ON COLUMN user_info.gender             IS '性别：0 未知 / 1 男 / 2 女（与 proto 一致）';
COMMENT ON COLUMN user_info.birthday           IS '生日（UTC 日期）；onboarding 定后不可改';
COMMENT ON COLUMN user_info.age                IS '年龄（冗余，编辑页可改）';
COMMENT ON COLUMN user_info.preferred_location IS '常驻地中文字符串，≤128（UI: Location）';
COMMENT ON COLUMN user_info.bio                IS '个人简介，≤500（service 层卡长度）';
COMMENT ON COLUMN user_info.profession         IS '职业（UI: Occupation；proto/VO 一律 occupation）';
COMMENT ON COLUMN user_info.education          IS '学历，≤128';
COMMENT ON COLUMN user_info.height             IS '身高，单位 cm（SMALLINT）';
COMMENT ON COLUMN user_info.phone_number       IS '联系方式手机号语义，非登录凭证';
COMMENT ON COLUMN user_info.email              IS '联系方式邮箱语义，非登录凭证';
COMMENT ON COLUMN user_info.custom_avatar      IS '自定义头像 JSONB：{originalKey,minKey,midKey}，只存 object_key';
COMMENT ON COLUMN user_info.regulation_status  IS '监管状态(DB 取值)：0 正常 / 2 Banned / 5 Suspended；封禁判定 IN (2,5)';
COMMENT ON COLUMN user_info.last_open_at       IS '最近一次解析/登录时间（UTC）';
COMMENT ON COLUMN user_info.deleted            IS '逻辑删除标志：0 正常 / 1 删除';
COMMENT ON COLUMN user_info.created_at         IS '创建时间（UTC）';
COMMENT ON COLUMN user_info.updated_at         IS '最后更新时间（UTC）';

-- ------------------------------------------------------------
-- 2. user_login_phone — 手机号 ↔ userId 绑定
-- 唯一约束 (phone_e164, app_name)：同号在不同 App 各自独立用户（design §9）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_login_phone
(
    id          BIGSERIAL   PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    phone_e164  VARCHAR(32) NOT NULL,
    app_name    VARCHAR(32) NOT NULL,
    verified_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE user_login_phone IS '手机号登录绑定表';
COMMENT ON COLUMN user_login_phone.id          IS '物理主键，不对外';
COMMENT ON COLUMN user_login_phone.user_id     IS '绑定的 userId（user_info.id）';
COMMENT ON COLUMN user_login_phone.phone_e164  IS 'E.164 规范化手机号';
COMMENT ON COLUMN user_login_phone.app_name    IS '绑定所属 App';
COMMENT ON COLUMN user_login_phone.verified_at IS '短信验证通过时间（UTC）';
COMMENT ON COLUMN user_login_phone.created_at  IS '创建时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_login_phone_phone_app
    ON user_login_phone (phone_e164, app_name);
CREATE INDEX IF NOT EXISTS idx_login_phone_user_id
    ON user_login_phone (user_id);

-- ------------------------------------------------------------
-- 3. user_third_party_registration — 第三方账号 ↔ userId 绑定
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_third_party_registration
(
    id                  BIGSERIAL    PRIMARY KEY,
    user_id             BIGINT       NOT NULL,
    platform            SMALLINT     NOT NULL,
    third_party_user_id VARCHAR(128) NOT NULL,
    google_email        VARCHAR(128),
    app_name            VARCHAR(32)  NOT NULL,
    status              SMALLINT     NOT NULL DEFAULT 1,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE user_third_party_registration IS '第三方账号登录绑定表';
COMMENT ON COLUMN user_third_party_registration.id                  IS '物理主键，不对外';
COMMENT ON COLUMN user_third_party_registration.user_id             IS '绑定的 userId';
COMMENT ON COLUMN user_third_party_registration.platform            IS '平台：1 Google / 2 Apple / 3 Facebook';
COMMENT ON COLUMN user_third_party_registration.third_party_user_id IS '三方账号唯一 id（已由网关校验）';
COMMENT ON COLUMN user_third_party_registration.google_email        IS 'Google 登录可选邮箱';
COMMENT ON COLUMN user_third_party_registration.app_name            IS '绑定所属 App';
COMMENT ON COLUMN user_third_party_registration.status              IS '状态：1 有效 / 0 解绑';
COMMENT ON COLUMN user_third_party_registration.created_at          IS '创建时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_third_party_platform_tpid
    ON user_third_party_registration (platform, third_party_user_id);
CREATE INDEX IF NOT EXISTS idx_third_party_user_id
    ON user_third_party_registration (user_id);

-- ------------------------------------------------------------
-- 4. user_device_registration — 设备 ↔ userId 绑定（快速登录）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_device_registration
(
    id         BIGSERIAL    PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    device_id  VARCHAR(128) NOT NULL,
    platform   SMALLINT     NOT NULL,
    app_name   VARCHAR(32)  NOT NULL,
    status     SMALLINT     NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE user_device_registration IS '设备快速登录绑定表';
COMMENT ON COLUMN user_device_registration.id         IS '物理主键，不对外';
COMMENT ON COLUMN user_device_registration.user_id    IS '绑定的 userId';
COMMENT ON COLUMN user_device_registration.device_id  IS '设备 id（iOS IDFV / Android SSAID）';
COMMENT ON COLUMN user_device_registration.platform   IS '设备平台：1 iOS / 2 Android';
COMMENT ON COLUMN user_device_registration.app_name   IS '绑定所属 App';
COMMENT ON COLUMN user_device_registration.status     IS '状态：1 有效 / 0 失效';
COMMENT ON COLUMN user_device_registration.created_at IS '创建时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_device_devid_platform_app
    ON user_device_registration (device_id, platform, app_name);
CREATE INDEX IF NOT EXISTS idx_device_user_id
    ON user_device_registration (user_id);

-- ------------------------------------------------------------
-- 5. user_interest — 兴趣标签（图片 ≤ 9 / 文字 ≤ 50，校验在 service 层）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_interest
(
    id         BIGSERIAL    PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    type       SMALLINT     NOT NULL,
    pic_key    VARCHAR(256),
    text       VARCHAR(64),
    sort_order SMALLINT     NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE user_interest IS '用户兴趣标签表，全量替换语义';
COMMENT ON COLUMN user_interest.id         IS '物理主键，不对外';
COMMENT ON COLUMN user_interest.user_id    IS '所属 userId';
COMMENT ON COLUMN user_interest.type       IS '类型：1 图片(pic_key 有效) / 2 文字(text 有效)';
COMMENT ON COLUMN user_interest.pic_key    IS '图片对象存储 key，不存 URL；App 自拼 CDN';
COMMENT ON COLUMN user_interest.text       IS '文字标签内容';
COMMENT ON COLUMN user_interest.sort_order IS '展示排序序号';
COMMENT ON COLUMN user_interest.created_at IS '创建时间（UTC）';

CREATE INDEX IF NOT EXISTS idx_user_interest_user_id
    ON user_interest (user_id);
