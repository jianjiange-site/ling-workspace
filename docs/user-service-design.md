# user-service 技术方案

> 状态: 草案 v0.1
> 目标读者: 在 `ling-workspace` 仓库下从零搭 `user-service` 的学员。
> 一切技术栈、基础设施、隔离前缀严格遵循 [`student-dev-guide.md`](./student-dev-guide.md) 与仓库根 `CLAUDE.md`;本文档不重复通用规范,只补 user-service 自己的业务设计 / 数据模型 / 流程。
> 约定:本仓库隔离前缀统一为 **`ling**;文档里凡是写 `<name>` / `<yourname>` / `<yourpinyin>` 的地方,都替换成 `ling`。

---

## 0. 30 秒概览

| 项 | 取值 |
|---|---|
| 服务名 | `user-service`(Java 包 `com.dating.user`) |
| 端口 | HTTP `8081` / gRPC `9091`(本机不冲突即可) |
| Proto 坐标 | `com.dating.ling.proto:user-proto:0.1.0`(发到共享 Nexus,见 `student-dev-guide §6.5`) |
| PG 库 | 共享 `ling-dating-dev`,本服务 4 张表加 Flyway history `flyway_history_user` |
| Redis key 前缀 | `ling:user:*` |
| MinIO bucket | `ling-dating`(全 workspace 共用一个,本服务头像走 `avatar/` 前缀) |
| Nacos namespace | `ling-dating-dev`(配置 + 注册同 namespace) |
| 调用方 | `mobile-gateway` / `post-service` / `match-service` / `im-service` |
| 依赖方 | `pay-service`(注册成功后加 60 金币,gRPC + Nacos discovery) |
| 第三方依赖 | 短信网关、活体检测服务、OAuth2 Provider(Google / Apple / WeChat 等) |

---

## 1. 服务定位

用户中心服务,管四件事:

1. **账号体系**:注册、登录、登出、注销、多认证方式绑定。
2. **身份凭证**:账号密码、手机号 + 短信验证码 + 活体检测、第三方 OAuth。
3. **基础资料**:昵称、性别、头像、年龄、种族。
4. **对内资料服务**:向 `post-service` / `match-service` / `im-service` 暴露批量资料、性别、好友列表等 RPC。

**与其他服务的边界:**

| 关注问题 | 归属 |
|---|---|
| 用户注册 / 登录 / 资料 | `user-service` |
| 金币余额 / 充值 / 消费流水 | `pay-service`(注册奖励也走它) |
| IM 开户 / OpenIM token / LiveKit token | `im-service`(本期不直接做,留扩展点) |
| 匹配 / 推荐 / 超喜欢 | `match-service` |
| 朋友圈内容 / Feed | `post-service` |
| 公网入口 / JWT 签发 | `mobile-gateway`(`user-service` 不签发 JWT,只返回 token claims) |

---

## 2. 架构

```
            [App / H5]
                │ HTTPS
                ▼
       [mobile-gateway]   ── JWT 签发/验签,注入 gRPC Metadata ──┐
                │ gRPC (Nacos: ling-dating-dev)                  │
                ▼                                                │
   ┌──────────────────────────────────────────────────────────┐ │
   │  user-service  (Spring Boot 3.3.5 / MVC + gRPC)           │ │
   │  - 注册 / 登录 / 登出 / 注销                               │ │
   │  - 手机号 + 短信验证码 + 活体检测                          │ │
   │  - 第三方 OAuth (Google / Apple / WeChat)                  │ │
   │  - 基础资料 CRUD + 缓存                                    │ │
   │  - 对内资料查询 RPC                                        │ │
   └──┬──────────────┬────────────────┬───────────────────────┘ │
      │              │                │                         │
      ▼              ▼                ▼                         │
  PostgreSQL    Redis 7         PayClient ─── gRPC ────────────► pay-service
  共享 dev      前缀=ling:user:*   注册成功 +60 金币(幂等)
  库=ling-dating-dev

   ┌─────────────────────────┐
   │ MinIO(共享 dev)         │ App presigned PUT 直传头像
   │ bucket=ling-dating      │ user-service 只存 avatar_key
   │ key=avatar/{uid}/...    │
   └─────────────────────────┘
```

- 公网入口只有 `mobile-gateway`;`user-service` 自身不暴露公网,REST `Controller` 只为本机 curl 调试。
- **JWT 由 `mobile-gateway` 签发**(gateway 持有 RSA 私钥);`user-service` 只负责验证账号凭证,返回 `AuthPayload`(含 `user_id` 与 `token_claims`),由 gateway 组装 JWT。
- 所有对第三方外部服务的 HTTP 调用(短信 / OAuth / 活体检测)封装在 `client/` 层,统一加超时、重试、兜底。

部署:本机 Jenkins 一条流水线 `mvn clean package` → `docker build` → `docker compose up -d`,容器跑在本机 docker 网络 `dating-app` 里,中间件全部连远端 `38.76.188.242`(见 `student-dev-guide §4 / §9.1`)。

---

## 3. 技术选型

严格按 `student-dev-guide §2`,这里只标注本服务多用到的依赖:

| 类别 | 选型 | 备注 |
|---|---|---|
| 语言 / 运行时 | JDK 21 | `eclipse-temurin:21-jre-alpine` |
| Web | Spring Boot 3.3.5 | parent `spring-boot-starter-parent` |
| ORM | MyBatis-Plus 3.5.9 | 单表 CRUD 走 BaseMapper / LambdaQueryWrapper;**禁多表 JOIN**(红线 1) |
| DB | PostgreSQL 16 | 列统一 `TIMESTAMPTZ`,连接 `SET TIME ZONE 'UTC'`(红线 8) |
| 迁移 | Flyway 10 | 本服务自己的 history 表 `flyway_history_user` |
| 缓存 | Redis 7 | key 前缀 `ling:`(见 `student-dev-guide §6.2`) |
| 对象存储 | MinIO,`dating-common` 的 `ObjectStorage` 接口 | bucket `ling-dating`,`path-style-access: true`(`student-dev-guide §6.3`) |
| 配置 / 注册 | Nacos 2.4 | namespace `ling-dating-dev` |
| gRPC | grpc 1.68.1 + protobuf 4.28.3 + `net.devh:grpc-server-spring-boot-starter:3.1.0.RELEASE` | 服务发现 `discovery:///pay-service` |
| Proto 依赖 | Nexus `com.dating.ling.proto:user-proto:0.1.0` | 同版本号只能发一次 |
| 密码哈希 | BCrypt(`spring-security-crypto`) | cost = 12,**禁止明文 / MD5 / SHA1** |
| 分布式锁 | Redisson | 锁 key 前缀 `ling:lock:user:*` |
| 第三方 HTTP | OkHttp / Spring WebClient | 封装在 client 层,统一超时与重试 |

> ⚠️ 学员阶段引入清单**外**的中间件(MQ / ES / Mongo / ZK)需要在 PR 里说明并被评审。

---

## 4. 包结构

照 `student-dev-guide §5` 模板,这里给本服务实际类布局:

```
com.dating.user
├── UserApplication                # @SpringBootApplication + @EnableScheduling + @EnableAsync
├── grpc/
│   └── UserGrpcService             # RPC 实现,只编排 service
├── controller/                     # 本机调试 REST 入口
│   └── UserController
├── service/                        # 业务编排 + 事务边界
│   ├── AuthService                 # 注册 / 登录 / 登出 / 注销
│   ├── ProfileService              # 资料 CRUD
│   └── ThirdPartyAuthService       # OAuth 登录编排
├── manager/                        # 单聚合 + 缓存读写
│   ├── UserManager
│   ├── AuthMethodManager
│   ├── LivenessManager
│   └── ProfileCacheManager
├── client/                         # 外部调用封装
│   ├── PayClient                   # gRPC → pay-service
│   ├── SmsClient                   # 短信网关
│   ├── LivenessClient              # 活体检测第三方
│   └── OAuthClient                 # Google / Apple / WeChat
├── mapper/                         # 一张表一个 Mapper
├── entity/                         # 表 1:1
├── config/
│   ├── SnowflakeIdGenerator
│   ├── RedisConfig
│   ├── RedissonConfig
│   └── GrpcClientConfig            # pay-service stub 注入
├── dto/
├── vo/
├── constant/                       # AuthType / Gender / ErrorCode
└── exception/                      # BizException + GlobalExceptionHandler
```

调用方向严格单向:`grpc / controller → service → manager → mapper`(红线 10)。

---

## 5. 数据模型(PostgreSQL)

4 张表全部满足以下底线:

- 业务主键命名 `<entity>_id`(`user_id` / `auth_id`),不直接对外暴露内部自增 `id`(红线 12)。
- 时间列 `TIMESTAMPTZ`,默认 `CURRENT_TIMESTAMP`(红线 8)。
- `deleted SMALLINT DEFAULT 0` 配合 MyBatis-Plus `@TableLogic`。

### 5.1 `users` — 用户主表

| 列 | 类型 | 说明 |
|---|---|---|
| `id`         | `bigserial PK` | 内部物理主键,**不对外** |
| `user_id`    | `BIGINT UNIQUE NOT NULL` | 雪花 ID,跨库稳定的业务主键 |
| `nickname`   | `VARCHAR(32)` | 昵称 |
| `gender`     | `SMALLINT DEFAULT 9` | 0=女 / 1=男 / 2=其他 / 9=未设置 |
| `avatar_key` | `VARCHAR(128)` | MinIO object key,**不存 URL** |
| `age`        | `SMALLINT` | 年龄,业务层校验 18..120 |
| `ethnicity`  | `VARCHAR(32)` | 种族 / 民族 |
| `status`     | `SMALLINT DEFAULT 1` | 0=禁用 / 1=正常 |
| `deleted`    | `SMALLINT DEFAULT 0` | 逻辑删除 |
| `created_at` | `TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP` | |
| `updated_at` | `TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP` | |

索引:
- `UNIQUE (user_id)`
- `(status, deleted)`

### 5.2 `user_auth_methods` — 认证方式表

| 列 | 类型 | 说明 |
|---|---|---|
| `id`          | `bigserial PK` | 内部 |
| `auth_id`     | `BIGINT UNIQUE NOT NULL` | 业务主键 |
| `user_id`     | `BIGINT NOT NULL` | 归属用户 |
| `auth_type`   | `SMALLINT NOT NULL` | 1=PASSWORD / 2=PHONE / 3=GOOGLE / 4=APPLE / 5=WECHAT |
| `identifier`  | `VARCHAR(255) NOT NULL` | phone / email / username / openid |
| `credential`  | `VARCHAR(255)` | password_hash / refresh_token / access_token |
| `extra`       | `JSONB` | 第三方 profile 快照(nickname/avatar 等) |
| `verified`    | `SMALLINT DEFAULT 1` | 手机号 / 活体是否通过验证 |
| `deleted`     | `SMALLINT DEFAULT 0` | |
| `created_at`  | `TIMESTAMPTZ` | |
| `updated_at`  | `TIMESTAMPTZ` | |

索引与约束:
- `UNIQUE (auth_type, identifier)` —— 同一种认证方式全局唯一,天然防重复注册
- `(user_id)`

设计意图:**一个用户可以绑定多个认证方式**(例如手机号 + 微信同时存在),登录时任意一种都能归一到同一个 `user_id`。

### 5.3 `liveness_checks` — 活体检测记录

| 列 | 类型 | 说明 |
|---|---|---|
| `id`                  | `bigserial PK` | 内部 |
| `check_id`            | `BIGINT UNIQUE NOT NULL` | 业务主键 |
| `user_id`             | `BIGINT` | 注册 / 登录后回填(启动时可能未知) |
| `auth_method_id`      | `BIGINT NOT NULL` | 关联手机号认证记录 |
| `vendor`              | `VARCHAR(32)` | 第三方厂商代码 |
| `vendor_request_id`   | `VARCHAR(128)` | 第三方流水号 |
| `status`              | `SMALLINT DEFAULT 2` | 0=失败 / 1=成功 / 2=处理中 |
| `score`               | `DECIMAL(5,4)` | 可信度分,业务层按需判断 |
| `raw_response`        | `JSONB` | 第三方原始回包,留审计 |
| `checked_at`          | `TIMESTAMPTZ` | |
| `created_at`          | `TIMESTAMPTZ` | |
| `updated_at`          | `TIMESTAMPTZ` | |

索引:
- `UNIQUE (check_id)`
- `(auth_method_id, created_at DESC)`

### 5.4 `registration_rewards` — 注册奖励发放记录(幂等 + 对账)

| 列 | 类型 | 说明 |
|---|---|---|
| `id`           | `bigserial PK` | 内部 |
| `reward_id`    | `BIGINT UNIQUE NOT NULL` | 业务主键 |
| `user_id`      | `BIGINT NOT NULL` | |
| `event_id`     | `VARCHAR(64) UNIQUE NOT NULL` | 注册事件幂等键,例如 `reg:{user_id}` |
| `coins`        | `INT NOT NULL` | 固定 60 |
| `status`       | `SMALLINT DEFAULT 0` | 0=待发放 / 1=成功 / 2=失败 |
| `pay_trace_id` | `VARCHAR(128)` | `pay-service` 返回的 trace_id |
| `created_at`   | `TIMESTAMPTZ` | |
| `updated_at`   | `TIMESTAMPTZ` | |

索引与约束:
- `UNIQUE (event_id)` —— 同一注册事件只发一次
- `UNIQUE (user_id)` —— 每个用户只享受一次注册奖励

**为什么需要这张表**:给新用户加金币是「钱」,必须可审计、可对账、可重试。即使 `pay-service` 超时,也能靠 `event_id` 幂等重入,**避免多发或漏发**。

### 5.5 Flyway

文件:`src/main/resources/db/migration/V20260620_01__init_user_tables.sql`

```yaml
spring:
  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: true
    table: flyway_history_user     # 服务独占,不和别的服务的 history 撞
```

历史 migration 一旦合并不可改,要改只能加新文件(`student-dev-guide §6.1`)。

---

## 6. Redis 缓存设计

**全表 key 必须带 `ling:` 前缀**,通过 `application-dev.yml` 的 `app.cache.key-prefix` 统一注入,业务代码用变量拼,不要散落硬编码(`student-dev-guide §6.2`)。

### 6.1 Key 全表

| Key Pattern | 类型 | TTL | 用途 |
|---|---|---|---|
| `ling:user:profile:{user_id}` | Hash | 7d | 用户基础资料 |
| `ling:user:auth:{auth_type}:{identifier}` | String | 30m | 认证方式 → `user_id` 映射,登录加速 |
| `ling:user:sms:code:{phone}` | String | 5m | 短信验证码 |
| `ling:user:sms:send:limit:{phone}` | String | 1m | 短信发送频控 |
| `ling:user:liveness:session:{session_id}` | String(Hash 序列化) | 10m | 活体检测 session 上下文 |
| `ling:user:token:blacklist:{jti}` | String | 直到 token 过期 | 登出 token 黑名单(若 gateway 选择集中式黑名单) |

### 6.2 缓存一致性:cache aside

资料更新走**先写库,再删缓存**:

```
UPDATE users ...
DEL ling:user:profile:{user_id}
```

下次读时回源 DB 并回填缓存。删缓存失败时容忍短暂不一致,后续读请求懒加载修复。

---

## 7. 对象存储(MinIO)

照 `student-dev-guide §6.3` 接 MinIO,要点:

| 项 | 值 |
|---|---|
| endpoint | `https://minio-api.jianjiange.site` |
| `path-style-access` | **true** |
| bucket | `ling-dating`(**workspace 唯一一个,所有服务共用**) |
| 本服务 object key 前缀 | `avatar/` |
| Key 完整格式 | `avatar/{user_id}/{yyyymm}/{uuid}.{ext}` |
| 临时上传 | `tmp/avatar/...`,bucket Lifecycle 24h 自动清 |

### 7.1 共享桶 + 前缀隔离

同 `post-service-design.md §7.1`:一个学员的整个 workspace 只开一个桶 `ling-dating`,不同服务靠 object key 顶层前缀隔离。`user-service` 只读写 `avatar/` 前缀,**不碰别的服务前缀**。

### 7.2 上传职责切分

| 阶段 | 谁干 | 怎么干 |
|---|---|---|
| App 选图 | 客户端 | 拍照 / 相册 |
| 申请 presigned PUT URL | App → `mobile-gateway` → `user-service.GetAvatarUploadUrl` | 后端校验 ext(jpg/jpeg/png/webp)、大小(≤ 5 MB by PUT policy),返回 URL + 预期 key |
| 直传 | App ↔ MinIO | 后端不读文件流 |
| 更新资料 | App → `user-service.UpdateProfile(avatar_key)` | 后端校验 key 前缀归属当前 user_id,落 `users.avatar_key` |
| 展示 | App | `${cdnBaseUrl}/ling-dating/{avatar_key}` 自拼(公开资产) |

### 7.3 出参契约

- VO / gRPC 出参一律回 `avatar_key`。
- **服务端绝不拼 URL 返回**。

### 7.4 avatar_key 归属校验

`UpdateProfile` 必须校验传入的 `avatar_key` 是否以 `avatar/{current_user_id}/` 开头,防止用户 A 上传后把 B 用户的 key 填到自己资料里。

---

## 8. gRPC 接口设计

proto 放在 workspace 根的 `proto/user/user.proto`,在 `proto/` 下 `mvn deploy` 推到 Nexus,坐标 `com.dating.ling.proto:user-proto:0.1.0`(`student-dev-guide §6.5`)。

### 8.1 面向 gateway 的 RPC

| RPC | 入参核心字段 | 出参 | 鉴权来源 |
|---|---|---|---|
| `RegisterByPassword` | `identifier`(username/email), `password` | `AuthPayload` | 无(注册) |
| `LoginByPassword` | `identifier`, `password` | `AuthPayload` | 无 |
| `SendPhoneCode` | `phone`, `region` | `success` | 无 |
| `InitLivenessCheck` | `vendor`, `context` | `session_id`, `vendor_token` | 无 |
| `VerifyLivenessResult` | `session_id`, `vendor_proof` | `verified` | 无 |
| `LoginByPhone` | `phone`, `code`, `liveness_session_id` | `AuthPayload` | 无 |
| `LoginByThirdParty` | `provider`, `code` / `id_token` | `AuthPayload` | 无 |
| `GetProfile` | `user_id` | `UserProfile` | gRPC Metadata user_id |
| `UpdateProfile` | `nickname`, `gender`, `avatar_key`, `age`, `ethnicity` | `UserProfile` | Metadata user_id(只能改自己) |
| `DeleteAccount` | `reason` | `success` | Metadata user_id |

### 8.2 面向内部服务的 RPC

| RPC | 入参 | 出参 | 调用方 |
|---|---|---|---|
| `BatchGetProfiles` | `repeated int64 user_id` | `repeated UserProfile` | `post-service` / `match-service` |
| `GetGenderByUserId` | `int64 user_id` | `int32 gender` | `post-service`(Feed 性别分桶) |
| `GetFriendUserIds` | `int64 user_id` | `repeated int64 user_id` | `post-service`(写扩散) |

> 如果本期 `post-service` 还没实现好友关系,`GetFriendUserIds` 可先桩实现(返空),等关系服务ready后无缝替换。

### 8.3 `AuthPayload`

```proto
message AuthPayload {
  int64  user_id      = 1;
  string nickname     = 2;
  string avatar_key   = 3;
  int32  gender       = 4;
  bool   is_new_user  = 5;                 // 是否本次新注册
  map<string, string> token_claims = 6;    // gateway 用来签发 JWT
}
```

`token_claims` 建议包含:
- `sub`: `user_id`
- `iss`: 固定发行方
- `iat` / `exp`: UTC 时间戳
- `jti`: JWT ID,用于登出黑名单

**user-service 不签发 JWT,也不持有 RSA 私钥**;鉴权中枢在 gateway。

### 8.4 错误码

| code | 含义 |
|---|---|
| 0 | OK |
| 1001 | 参数错误 |
| 1002 | 验证码错误 / 过期 |
| 1003 | 活体检测失败 |
| 1004 | 密码错误 |
| 1005 | 账号不存在 |
| 1006 | 账号已存在 |
| 1007 | OAuth 校验失败 |
| 1008 | 第三方服务不可用 |
| 1009 | 昵称非法 |
| 1010 | 头像 key 不合法 |
| 4030 | 权限不足 |
| 5000 | 内部错误 |

REST 兜底:全局 `@RestControllerAdvice` 把 `BizException` 转 `Result{code, message, data}`,HTTP 200。

---

## 9. 核心业务流程

### 9.1 账号密码注册

```
App ─ RegisterByPassword(identifier, password) ─→ user-service
  1. 参数校验:identifier 格式(username/email)、password 强度(≥8 位,含字母+数字)
  2. 查 auth_method:
     SELECT user_id FROM user_auth_methods
     WHERE auth_type = 1 AND identifier = ? AND deleted = 0
     存在 → ACCOUNT_EXISTS
  3. snowflake.nextId() → user_id; 再 nextId() → auth_id
  4. @Transactional:
     - INSERT users (user_id, status=1)
     - INSERT user_auth_methods (auth_id, user_id, PASSWORD, identifier, BCrypt(password))
  5. @Async grantRegistrationReward(user_id, eventId="reg:" + user_id)
  6. 返回 AuthPayload{user_id, is_new_user=true, token_claims}
```

> 注册奖励异步发放,失败不影响注册成功。

### 9.2 账号密码登录

```
1. 查 auth_method:
   SELECT * FROM user_auth_methods
   WHERE auth_type = 1 AND identifier = ? AND deleted = 0
2. 不存在 → 统一返回「账号或密码错误」(不暴露账号是否存在)
3. BCrypt.checkpw(inputPassword, credential) 失败 → 同上
4. 查 users: status=0 → ACCOUNT_DISABLED
5. 返回 AuthPayload{is_new_user=false}
```

### 9.3 手机号登录 + 活体检测

流程拆成三步,**活体结果必须由服务端反查第三方**,不能只信任 App 上报。

#### Step 1: 发送短信验证码

```
App ─ SendPhoneCode(phone, region) ─→ user-service
  1. 手机号格式校验
  2. 频控:INCR ling:user:sms:send:limit:{phone};TTL 60s;>1 次则拒绝
  3. 生成 6 位随机码;SET ling:user:sms:code:{phone} EX 300
  4. 异步调用 SmsClient.send(phone, code)
     - 发送失败只打日志,不阻塞(验证码已生成,App 可重发)
  5. 返回 success
```

#### Step 2: 启动活体检测

```
App ─ InitLivenessCheck(vendor=FACEID, context=REGISTER) ─→ user-service
  1. 生成 session_id
  2. 调用 LivenessClient.initSession(vendor, context) 获取第三方 token / getUrl
  3. HSET ling:user:liveness:session:{session_id}
       vendor, token, status=PENDING, created_at
     EX 600
  4. 返回 {session_id, vendor_token, next_action}
```

App 拿到 `vendor_token` 后调第三方 SDK 完成刷脸,第三方返回一个 `vendor_proof`(或 App 通过后端回调)。

#### Step 3: 登录 / 注册

```
App ─ LoginByPhone(phone, code, liveness_session_id, vendor_proof) ─→ user-service
  1. 验证码校验:
     - Lua: GET ling:user:sms:code:{phone}; 不匹配则 DECR 剩余次数; 匹配则 DEL
     - 失败 → CODE_ERROR
  2. 活体校验:
     - GET ling:user:liveness:session:{session_id},确认未过期
     - LivenessClient.verify(vendor, vendor_proof, session.token) 反查第三方
     - 失败 → LIVENESS_FAILED
  3. 根据 phone 查 auth_method (auth_type=2):
     - 存在 → 取出 user_id,登录
     - 不存在 → 创建新用户(同 §9.1 步骤 3-4),并 INSERT phone auth_method,verified=1
  4. INSERT liveness_checks 记录结果
  5. 仅当 is_new_user=true 时异步 grantRegistrationReward
  6. 返回 AuthPayload
```

### 9.4 第三方授权登录

```
App ─ LoginByThirdParty(provider=GOOGLE, id_token) ─→ user-service
  1. OAuthClient.verifyIdToken(provider, id_token)
     - Google: 调 https://oauth2.googleapis.com/tokeninfo?id_token=...
     - Apple: JWT + JWK 验证
     - WeChat: 调 auth.code2Session
  2. 提取 openid/sub 与 profile 快照(nickname, avatar_url)
  3. 查 auth_method:
     SELECT user_id FROM user_auth_methods
     WHERE auth_type = ? AND identifier = openid
     - 存在 → 登录;可选更新 extra 快照
     - 不存在 → 创建用户 + auth_method, is_new_user=true
  4. 仅当新用户时异步 grantRegistrationReward
  5. 返回 AuthPayload
```

### 9.5 注册奖励:+60 金币

这是**跨服务调用 + 钱**,必须幂等、可审计、可对账。

```java
@Async
public void grantRegistrationReward(Long userId, String eventId) {
    // 1. 幂等:先插 registration_rewards,event_id 唯一
    int inserted = rewardMapper.insertIgnore(userId, eventId, 60);
    if (inserted == 0) {
        return; // 已处理过
    }

    // 2. 调 pay-service gRPC AddCoins
    try {
        AddCoinsResponse resp = payClient.addCoins(
            userId, 60, "REGISTRATION_REWARD", eventId
        );
        rewardMapper.updateStatus(eventId, 1, resp.getTraceId());
    } catch (Exception e) {
        // 3. 失败不抛异常,留待定时对账 Job 重试
        log.error("Registration reward failed, userId={} eventId={}", userId, eventId, e);
    }
}
```

**pay-service 侧约束**:`AddCoins` 必须以 `eventId` 为幂等键,保证同一 `eventId` 只加一次 60 金币。

**对账 Job**(可选,部署后补):
- 每分钟扫描 `registration_rewards` 中 `status=0` 且创建超过 30 秒的记录。
- 重调 `payClient.addCoins`,靠幂等键防止重复。

### 9.6 资料更新(UpdateProfile)

```
1. 从 gRPC Metadata 取 current_user_id
2. 校验只能修改自己的资料;目标 user_id 不一致 → 4030
3. 校验:
   - nickname 长度 1..32,敏感词过滤
   - gender ∈ {0,1,2,9}
   - age ∈ [18, 120]
   - avatar_key 以 avatar/{current_user_id}/ 开头
4. 分布式锁:ling:lock:user:profile:{user_id}
5. @Transactional:
   - UPDATE users
   - 若 avatar_key 变更,旧 key 保留(可异步清理)
6. DEL ling:user:profile:{user_id}
7. 返回最新 UserProfile
```

---

## 10. 安全 / 鉴权 / 风控

### 10.1 鉴权

- JWT 签发于 `mobile-gateway`;`user-service` 不签发 JWT,也不持有 RSA 私钥。
- 对内 RPC(`BatchGetProfiles` / `GetGenderByUserId`)在信任网络内可被其他服务调用。
- 敏感操作(`UpdateProfile` / `DeleteAccount`)必须带 Metadata `x-user-id`,并校验 ownership。

### 10.2 密码

- **BCrypt**,cost=12;**禁止明文、MD5、SHA1**存储。
- 登录失败不区分「账号不存在」或「密码错误」,统一返回「账号或密码错误」。

### 10.3 验证码

- 6 位数字,TTL 5 分钟。
- 同一手机号 1 分钟内最多发送 1 条。
- 验证时 Lua 原子 GET + 剩余次数判断 + DEL,防止并发重复使用。

### 10.4 活体检测

- **必须服务端反查**第三方结果,不能只信任 App 上报的 `success` 标志。
- 活体 session 一次性使用,10 分钟有效。
- 活体结果记录保留 90 天,用于风控审计。

### 10.5 头像

- 只接受 jpg / jpeg / png / webp,最大 5 MB(在 presigned URL policy 中限制)。
- `avatar_key` 必须匹配 `avatar/{current_user_id}/` 前缀。

### 10.6 风控扩展点

- 同一设备 / IP 短时间大量注册:Redis 计数 + 图形验证码。
- 手机号黑名单:Nacos 配置 hot reload。
- 敏感昵称:本地词库 + 第三方审核(本期不做,留扩展)。

---

## 11. 一致性 / 并发 / 幂等

| 场景 | 风险 | 解法 |
|---|---|---|
| 同一手机号并发登录/注册 | 创建两个 user | `UNIQUE(auth_type, identifier)` + `INSERT ... ON CONFLICT DO NOTHING`,再 `SELECT` |
| 注册奖励重复发放 | 60 金币多发 | `registration_rewards.event_id UNIQUE` + `pay-service` 幂等 |
| 并发更新资料 | 缓存与 DB 不一致 | Redisson 分布式锁 + cache aside |
| 短信验证码并发验证 | 重复使用 | Lua 原子 GET + 减次数 + DEL |
| 第三方 OAuth 回调重放 | 重复创建账号 | `UNIQUE(auth_type, identifier)` |
| 头像并发上传 | 旧 key 被覆盖 | 新 key 写成功后再更新 users,旧 key 异步清理 |

**事务红线**(`student-dev-guide §7.4` / 红线 9):
- `@Transactional` 只在 service 方法,不嵌套远程调用。
- 注册奖励异步 best-effort;`pay-service` 幂等兜底。

---

## 12. 失败模式 / 降级

| 故障 | 影响 | 降级 |
|---|---|---|
| `pay-service` 超时 | 注册奖励未到账 | 记录 `status=2`,定时对账 Job 重试;用户已可正常登录 |
| 短信网关故障 | 验证码收不到 | 返回错误,提示稍后重试;**不伪造验证码** |
| 活体检测第三方故障 | 手机号登录不可用 | 提示使用账号密码或第三方登录 |
| OAuth 厂商故障 | 第三方登录不可用 | 提示使用其他登录方式 |
| Redis 挂 | 缓存 miss、频控失效 | DB 兜底;频控降级为弱限制 |
| PG 主库挂 | 全服务不可用 | gateway 熔断本服务 |

---

## 13. 监控 & 可观测

**日志**(`student-dev-guide §7.5 / §9.2`):
- SLF4J 打 stdout,**禁写文件**;本机 Promtail → Loki,Grafana `http://localhost:3000` 查询。
- ERROR 必带堆栈:`log.error("xxx failed, userId={}", userId, e)`。
- 关键链路带 `traceId` / `userId`。
- 关键 keyword:
  - `User registered: userId={} authType={} isNew={}`
  - `User login: userId={} authType={}`
  - `Liveness check: sessionId={} userId={} result={}`
  - `Registration reward: userId={} eventId={} status={}`
  - `Profile updated: userId={}`

**指标**(本机暂不强求,接 Prometheus 后):

| 指标 | 类型 | 含义 |
|---|---|---|
| `user.register.{success,fail}` | Counter | 注册结果 |
| `user.login.{success,fail}` | Counter(tag: auth_type) | 登录结果 |
| `user.liveness.{success,fail}` | Counter | 活体检测结果 |
| `user.profile.update` | Counter | 资料更新次数 |
| `user.registration.reward.fail` | Counter | 注册奖励发放失败 |
| `user.rpc.pay.fail` | Counter(tag: method) | 调 pay-service 失败 |
| `user.oauth.{provider}.fail` | Counter | OAuth 厂商失败 |

---

## 14. 实施步骤(学员落地清单)

按 `student-dev-guide §3 / §9` 走,顺序如下:

### Day 1: 基础

- [ ] 在 `dating-server/` 下复制 `example-service` → `user-service`,改包名 `com.dating.user`(`student-dev-guide §A`)
- [ ] `proto/user/user.proto` 编 10+ 个 RPC + message;`mvn deploy` 推到 Nexus(`com.dating.ling.proto:user-proto:0.1.0`)
- [ ] `user-service/pom.xml` 加依赖:
  - `com.dating.ling.proto:user-proto:0.1.0`
  - `grpc-server-spring-boot-starter:3.1.0.RELEASE` + `grpc-netty-shaded:1.68.1`
  - `mybatis-plus-spring-boot3-starter:3.5.9` + `postgresql` + `flyway-core` + `flyway-database-postgresql`
  - `redisson-spring-boot-starter`
  - `dating-common`(对象存储)
  - `spring-security-crypto`(BCrypt)

### Day 2: 数据层

- [ ] Flyway `V20260620_01__init_user_tables.sql`:4 张表 + 索引
- [ ] 在 Nacos `ling-dating-dev` namespace 配 `user-service-dev.yaml`,Redis/PG/MinIO/Snowflake worker-id 都从这里读
- [ ] 4 个 Entity + 4 个 Mapper

### Day 3: 认证核心

- [ ] `AuthService`:账号密码注册 / 登录
- [ ] `ProfileService`:资料 CRUD + 缓存
- [ ] `BizException` + `ErrorCode` + `GlobalExceptionHandler`
- [ ] 跑通本机:Postman 测 REST 注册 / 登录 / 改资料

### Day 4: gRPC + 第三方 client

- [ ] `UserGrpcService` 实现 RPC
- [ ] `SmsClient` / `OAuthClient` / `LivenessClient` 桩实现(先不联调真实第三方,返回固定成功)
- [ ] `PayClient` gRPC → `pay-service`(先桩实现,或直接用桩)

### Day 5: 手机号 + 活体 + 注册奖励

- [ ] `SendPhoneCode` / `LoginByPhone`
- [ ] `InitLivenessCheck` / `VerifyLivenessResult` 流程
- [ ] 异步 `grantRegistrationReward` + `registration_rewards` 幂等表
- [ ] 用 `grpcurl` 测:注册 → 登录 → 改资料

### Day 6: 接入 + 部署

- [ ] 在 `mobile-gateway` 加 `/user/*` 路由,JWT 签发/验签,注入 gRPC Metadata
- [ ] 写 `Dockerfile`(多阶段 `maven:3.9-temurin-21` → `temurin:21-jre-alpine`)
- [ ] 加到 `deploy/docker-compose.dev.yml`,容器名 `ling-user-service-dev`,网络 `dating-app`
- [ ] 本机 Jenkins 流水线追加 `user-service` choice,push 后手动 Build
- [ ] 浏览器开 `http://localhost:3000` Grafana 看 Loki 日志确认启动正常

### Day 7+: 迭代

- [ ] 集成测试:Testcontainers 起真 PG + Redis 跑端到端
- [ ] 替换 `SmsClient` / `OAuthClient` / `LivenessClient` 为真实第三方(凭据进 Nacos)
- [ ] 对账 Job:重试 `status=0/2` 的注册奖励记录
- [ ] 接 `im-service`:新用户注册时异步开户(红线 6,必须经 `im-service` gRPC)
- [ ] 接 Actuator + Prometheus 暴指标

---

## 15. 红线 self-check(对照 `student-dev-guide §10`)

| # | 红线 | 本设计如何遵守 |
|---|---|---|
| 1 | 多表 JOIN | 所有 Mapper 单表;`users` / `auth_methods` / `liveness_checks` 在 service 层拼装 |
| 2 | 跨服务直连别人库 / Redis / 桶 | 金币走 `PayClient` gRPC;头像自己管 `avatar/` 前缀,不读别的服务 key |
| 3 | 服务间 HTTP 互调 | 与 `pay-service` 全 gRPC;第三方 HTTP 只对外部(SMS/OAuth/活体) |
| 4 | 凭据进 git | `application*.yml` 全部 `${ENV}` 占位,真值进 Nacos |
| 5 | 引入清单外中间件 | 只用 PG + Redis + MinIO |
| 6 | 自建 WebSocket / 直调 OpenIM | 本期不产生 IM 消息;未来开户走 `im-service` gRPC |
| 7 | 生产用公网 IP 访问 PG/Redis/Nacos | 本机 dev 用 `38.76.188.242` 是规范;若部署到生产侧自然切容器名 |
| 8 | `TIMESTAMP` 或写死 `Asia/Shanghai` | 全 `TIMESTAMPTZ`,Hikari `connection-init-sql: SET TIME ZONE 'UTC'`,容器 `TZ=UTC` |
| 9 | 跨服务事务 | `@Transactional` 内不嵌远程调用;注册奖励 `@Async` 在事务外 |
| 10 | controller 直调 mapper | 严格 `controller → service → manager → mapper` 单向 |
| 11 | Redis 当数据库 | 所有状态能从 PG 重建;验证码 / session 过期可重发 |
| 12 | 对外暴露内部 `id` | 所有 RPC / VO 用业务主键 `user_id` / `auth_id` / `check_id` |

---

## 16. 附录:核心 SQL 速查

```sql
-- 用户主表
CREATE TABLE users (
    id         bigserial PRIMARY KEY,
    user_id    BIGINT UNIQUE NOT NULL,
    nickname   VARCHAR(32),
    gender     SMALLINT DEFAULT 9,
    avatar_key VARCHAR(128),
    age        SMALLINT,
    ethnicity  VARCHAR(32),
    status     SMALLINT DEFAULT 1,
    deleted    SMALLINT DEFAULT 0,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

-- 认证方式表
CREATE TABLE user_auth_methods (
    id          bigserial PRIMARY KEY,
    auth_id     BIGINT UNIQUE NOT NULL,
    user_id     BIGINT NOT NULL,
    auth_type   SMALLINT NOT NULL,
    identifier  VARCHAR(255) NOT NULL,
    credential  VARCHAR(255),
    extra       JSONB,
    verified    SMALLINT DEFAULT 1,
    deleted     SMALLINT DEFAULT 0,
    created_at  TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (auth_type, identifier)
);
CREATE INDEX idx_auth_user_id ON user_auth_methods(user_id);

-- 活体检测记录
CREATE TABLE liveness_checks (
    id                bigserial PRIMARY KEY,
    check_id          BIGINT UNIQUE NOT NULL,
    user_id           BIGINT,
    auth_method_id    BIGINT NOT NULL,
    vendor            VARCHAR(32),
    vendor_request_id VARCHAR(128),
    status            SMALLINT DEFAULT 2,
    score             DECIMAL(5,4),
    raw_response      JSONB,
    checked_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_liveness_auth_method_id ON liveness_checks(auth_method_id, created_at DESC);

-- 注册奖励发放记录
CREATE TABLE registration_rewards (
    id           bigserial PRIMARY KEY,
    reward_id    BIGINT UNIQUE NOT NULL,
    user_id      BIGINT NOT NULL,
    event_id     VARCHAR(64) UNIQUE NOT NULL,
    coins        INT NOT NULL,
    status       SMALLINT DEFAULT 0,
    pay_trace_id VARCHAR(128),
    created_at   TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id)
);
```

---

> 本文档最后更新:2026-06-20
> 任何冲突以仓库根 `CLAUDE.md` 与 `student-dev-guide.md` 为准。
