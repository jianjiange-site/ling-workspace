-- ============================================================
-- payment-service 初始化建表（docs/payment-service-design.md §3）
-- Flyway history 表: flyway_history_payment (application.yml 中配置)
-- 时区: 全部 TIMESTAMPTZ，应用层 SET TIME ZONE 'UTC'（红线 5）
-- 主键: 雪花 ID（应用层 SnowflakeIdGenerator 生成，assign_id）
-- 逻辑删除: deleted SMALLINT 0/1（与 MyBatis-Plus @TableLogic 全局配置一致）
--
-- 合并了设计文档 V1~V6 的最终形态（付费币 / GRANTED 状态 / 幂等键 等一次到位）。
-- ============================================================

-- ------------------------------------------------------------
-- 1. coin_accounts — 金币账户（免费 + 付费双账户，每用户一行，乐观锁）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS coin_accounts
(
    user_id      BIGINT      PRIMARY KEY,
    balance      BIGINT      NOT NULL DEFAULT 0 CHECK (balance >= 0),        -- 免费金币
    paid_balance BIGINT      NOT NULL DEFAULT 0 CHECK (paid_balance >= 0),   -- 付费金币
    version      INT         NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted      SMALLINT    NOT NULL DEFAULT 0
);
COMMENT ON TABLE  coin_accounts              IS '金币账户，免费 balance + 付费 paid_balance 双账户';
COMMENT ON COLUMN coin_accounts.version      IS '乐观锁版本号';

-- ------------------------------------------------------------
-- 2. coin_ledger — 金币流水（append-only 审计，幂等键部分唯一）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS coin_ledger
(
    id                 BIGINT      PRIMARY KEY,
    user_id            BIGINT      NOT NULL,
    type               VARCHAR(20) NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    amount             BIGINT      NOT NULL DEFAULT 0,   -- 免费币变动量
    balance_after      BIGINT      NOT NULL DEFAULT 0,   -- 免费币变动后余额
    paid_amount        BIGINT      NOT NULL DEFAULT 0,   -- 付费币变动量
    paid_balance_after BIGINT      NOT NULL DEFAULT 0,   -- 付费币变动后余额
    reason             VARCHAR(255),
    extra              JSONB,
    idempotency_key    VARCHAR(64),                      -- 幂等键（可空）
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT    NOT NULL DEFAULT 0
);
COMMENT ON TABLE coin_ledger IS '金币流水，append-only';
-- 幂等：同一 (user_id, idempotency_key) 全局唯一（key 非空时），并发扣减撞唯一键回放上次结果
CREATE UNIQUE INDEX IF NOT EXISTS uk_coin_ledger_idem
    ON coin_ledger (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_coin_ledger_user_time
    ON coin_ledger (user_id, created_at DESC);

-- ------------------------------------------------------------
-- 3. user_subscription — 订阅（生效中每用户仅一条）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_subscription
(
    id         BIGINT      PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    tier       SMALLINT    NOT NULL DEFAULT 1,  -- 1=FREE 2=WEEKLY 3=MONTHLY 4=YEARLY（对齐 payment.proto）
    expires_at TIMESTAMPTZ,                     -- NULL 或 < now() 视为过期
    source     VARCHAR(20),                     -- IAP_APPLE / IAP_GOOGLE / TEST / ADMIN
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted    SMALLINT    NOT NULL DEFAULT 0
);
COMMENT ON TABLE user_subscription IS '订阅档位，软删保留历史';
-- 生效中（deleted=0）每用户只一条
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_subscription_active
    ON user_subscription (user_id) WHERE deleted = 0;

-- ------------------------------------------------------------
-- 4. payment_orders — 支付订单（状态机 INIT→PAID→GRANTED / FAILED）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS payment_orders
(
    id                 BIGINT      PRIMARY KEY,
    user_id            BIGINT      NOT NULL,
    order_id           VARCHAR(64) NOT NULL,   -- 业务订单号，唯一（防重关键）
    product_id         VARCHAR(128) NOT NULL,
    amount             NUMERIC(16,4) NOT NULL DEFAULT 0,   -- 金额（元）
    currency           VARCHAR(10)  NOT NULL DEFAULT 'USD',
    payment_channel    VARCHAR(32)  NOT NULL CHECK (payment_channel IN ('APPLE_IAP','GOOGLE_BILLING','PAYPAL','STRIPE')),
    status             VARCHAR(20)  NOT NULL DEFAULT 'INIT' CHECK (status IN ('INIT','PAID','GRANTED','FAILED')),
    refund_status      VARCHAR(20)  NOT NULL DEFAULT 'NONE' CHECK (refund_status IN ('NONE','PARTIAL','FULL')),
    refunded_amount    NUMERIC(16,4) NOT NULL DEFAULT 0,
    ext_transaction_id VARCHAR(128),           -- 第三方交易号（PayPal order id）
    notify_status      VARCHAR(20)  NOT NULL DEFAULT 'NONE',
    notify_count       INT          NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT     NOT NULL DEFAULT 0
);
COMMENT ON TABLE  payment_orders        IS '支付订单';
COMMENT ON COLUMN payment_orders.status IS 'INIT→PAID→GRANTED（幂等锚点）/ FAILED';
CREATE UNIQUE INDEX IF NOT EXISTS uk_payment_orders_order_id
    ON payment_orders (order_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_payment_orders_user
    ON payment_orders (user_id, created_at DESC);

-- ------------------------------------------------------------
-- 5. user_wallets — 法币钱包（提现用，⏳ 业务未启用，表先就位）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_wallets
(
    user_id        BIGINT       PRIMARY KEY,
    balance        NUMERIC(16,4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    frozen_balance NUMERIC(16,4) NOT NULL DEFAULT 0 CHECK (frozen_balance >= 0),
    version        INT          NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT     NOT NULL DEFAULT 0
);
COMMENT ON TABLE user_wallets IS '法币钱包（提现用），乐观锁 version';

-- ------------------------------------------------------------
-- 6. user_wallet_entries — 钱包流水（append-only 审计）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_wallet_entries
(
    id             BIGINT       PRIMARY KEY,
    user_id        BIGINT       NOT NULL,
    entry_type     VARCHAR(20)  NOT NULL CHECK (entry_type IN ('INCOME','WITHDRAW_FREEZE','WITHDRAW_SUCCESS','WITHDRAW_FAIL','ADMIN_ADJUST')),
    amount         NUMERIC(16,4) NOT NULL,
    before_balance NUMERIC(16,4) NOT NULL,
    after_balance  NUMERIC(16,4) NOT NULL,
    order_id       VARCHAR(64),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT     NOT NULL DEFAULT 0
);
COMMENT ON TABLE user_wallet_entries IS '钱包流水，append-only';
CREATE INDEX IF NOT EXISTS idx_wallet_entries_user
    ON user_wallet_entries (user_id, created_at DESC);

-- ------------------------------------------------------------
-- 7. withdraw_records — 提现记录（⏳ 业务未启用，表先就位）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS withdraw_records
(
    id              BIGINT       PRIMARY KEY,
    user_id         BIGINT       NOT NULL,
    withdraw_no     VARCHAR(64)  NOT NULL,
    amount          NUMERIC(16,4) NOT NULL,   -- 含手续费
    fee             NUMERIC(16,4) NOT NULL DEFAULT 0,
    real_amount     NUMERIC(16,4) NOT NULL,   -- 到账 = amount - fee
    payment_channel VARCHAR(32)  NOT NULL CHECK (payment_channel IN ('PAYPAL','STRIPE','BANK')),
    channel_account VARCHAR(255) NOT NULL,     -- 收款账户（加密存储）
    status          VARCHAR(20)  NOT NULL DEFAULT 'INIT'
                    CHECK (status IN ('INIT','AUDITING','PROCESSING','SUCCESS','FAILED','REJECTED')),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
COMMENT ON TABLE withdraw_records IS '提现记录';
CREATE UNIQUE INDEX IF NOT EXISTS uk_withdraw_no
    ON withdraw_records (withdraw_no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_withdraw_user
    ON withdraw_records (user_id, created_at DESC);
