-- ============================================================
-- mobile-gateway 鉴权域建表（V1，design §4 / §5.1）
-- Flyway history 表: flyway_history_gateway（application.yml 配置，服务独占）
-- 时区: 全部 TIMESTAMPTZ，连接 session SET TIME ZONE 'UTC'（红线 5）
-- 边界: 仅鉴权域 auth_* 两表，不放任何业务表；业务数据一律 gRPC 调下游（红线 2/4）
-- ============================================================

-- ------------------------------------------------------------
-- 1. auth_device — 设备指纹（登录 / 异常告警时使用，design §5.1）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS auth_device
(
    id            BIGSERIAL    PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    device_id     VARCHAR(128) NOT NULL,
    platform      SMALLINT     NOT NULL DEFAULT 0,
    app_name      VARCHAR(32)  NOT NULL,
    last_login_at TIMESTAMPTZ,
    deleted       SMALLINT     NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE  auth_device               IS '网关设备指纹表，登录态绑定与风控告警使用';
COMMENT ON COLUMN auth_device.id            IS '物理主键，不对外';
COMMENT ON COLUMN auth_device.user_id       IS '绑定的 userId（下游 user-service.id）';
COMMENT ON COLUMN auth_device.device_id     IS '设备 id（iOS IDFV / Android SSAID）';
COMMENT ON COLUMN auth_device.platform      IS '设备平台：0 未知 / 1 iOS / 2 Android';
COMMENT ON COLUMN auth_device.app_name      IS '登录来源 App';
COMMENT ON COLUMN auth_device.last_login_at IS '最近一次登录时间（UTC）';
COMMENT ON COLUMN auth_device.deleted       IS '逻辑删除：0 正常 / 1 删除';
COMMENT ON COLUMN auth_device.created_at    IS '创建时间（UTC）';
COMMENT ON COLUMN auth_device.updated_at    IS '最后更新时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_auth_device_user_device
    ON auth_device (user_id, device_id);
CREATE INDEX IF NOT EXISTS idx_auth_device_user_id
    ON auth_device (user_id);

-- ------------------------------------------------------------
-- 2. auth_refresh_token — refresh token（opaque，hash 后存，design §5.1）
-- 轮换语义：refresh 时旧记录置 used，签发新对；强制登出置 revoked
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS auth_refresh_token
(
    id         BIGSERIAL   PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    device_id  VARCHAR(128) NOT NULL,
    token_hash VARCHAR(64)  NOT NULL,
    status     SMALLINT     NOT NULL DEFAULT 1,
    expired_at TIMESTAMPTZ  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE  auth_refresh_token            IS '网关 refresh token 表，存 opaque token 的 SHA-256 hash（不存明文）';
COMMENT ON COLUMN auth_refresh_token.id         IS '物理主键，不对外';
COMMENT ON COLUMN auth_refresh_token.user_id    IS '所属 userId';
COMMENT ON COLUMN auth_refresh_token.device_id  IS '签发时所在设备；刷新时校验一致（design §5.1）';
COMMENT ON COLUMN auth_refresh_token.token_hash IS 'refresh token 的 SHA-256 hex；唯一索引防重放';
COMMENT ON COLUMN auth_refresh_token.status     IS '状态：1 active / 2 used(已轮换) / 3 revoked(强制登出)';
COMMENT ON COLUMN auth_refresh_token.expired_at IS '过期时间（UTC）';
COMMENT ON COLUMN auth_refresh_token.created_at IS '创建时间（UTC）';
COMMENT ON COLUMN auth_refresh_token.updated_at IS '最后更新时间（UTC）';

CREATE UNIQUE INDEX IF NOT EXISTS uidx_auth_refresh_token_hash
    ON auth_refresh_token (token_hash);
CREATE INDEX IF NOT EXISTS idx_auth_refresh_token_user
    ON auth_refresh_token (user_id);
