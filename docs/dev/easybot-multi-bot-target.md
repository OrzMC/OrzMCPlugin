# EasyBot 多机器人：target 首段从「平台名」变成「bot 实例 id」

> **状态：现行（2026-12-07 线上事故复盘）** ｜ 最后更新：2026-12-07
>
> 一句话：EasyBot 0.0.44+ 把 **bot 实例**提升为一等公民（RFC-0002），`target = <bot_id>:<chatId>`，
> 首段是 **bot id** 而不是 transport 平台名。插件曾写死用事件的 `platform` 拼 target，导致多机器人部署下
> 群消息回复与 `$` 指令**全部失效且只有一行 WARN**。

---

## 1. 现场证据（测试服 2026-12-07，EasyBot 0.0.51）

插件 `easybot.yml`（浏览器配置，target 已是 bot id 形态）：

```yaml
platforms:
  qq:
    enabled: true
    admin_group: qq_orzmc:A57A920F20FC85C853E321D7D421189D
    admin_dm:    qq_orzmc:6BF17CB596BF1D34CE967CE1AC80C78F
```

服务端日志（`InstanceLog/<instance>.log`）：

```
[OrzMC] EasyBot WebSocket 认证成功
[OrzMC] 配置健康检查发现问题:
[OrzMC]  - 格式: easybot.platforms.qq.admin_group 平台前缀应为 'qq:'      # ← 检查器也在要求错的东西
[OrzMC] EasyBot 忽略未授权会话消息: platform=qq, target=qq:A57A920F20FC85C853E321D7D421189D
[OrzMC] EasyBot 忽略未授权会话消息: platform=qq, target=qq:A57A920F…        # 群里发 $h → 无任何回复
```

EasyBot 侧（同样跑在同一台机器的 `E:\orzmc\easybot\data`）：

```yaml
# bots.yaml —— 迁移后的实例 id 不是平台名
bots:
- { id: qq_orzmc,     platform: qq }
- { id: feishu_orzmc, platform: feishu }
```

链路对照：

| 环节 | 插件当时的行为 | 网关要求 | 结果 |
|---|---|---|---|
| 入站门槛 | 事件 `platform=qq` + `chat_id` → 拼出 `qq:<chat>` | 配置里是 `qq_orzmc:<chat>` | 判为陌生会话，**静默丢弃** |
| 入站回复 | 回 `qq:<chat>` | 首段是 bot id；同平台多实例时直接 400 | 单实例靠平台名回退能活，多实例必 400 |
| 配置检查 | 要求首段 == 平台名 | 首段是 bot id | 把正确配置报成格式错误，引导用户改错 |

## 2. 网关契约（EasyBot 侧，`crates/easybot-api/src/routes/messages.rs`）

- `resolve_target(state, target)`：`parse_target` 拆出 `(segment, chat_id)`，首段交给
  `adapter_manager.resolve_target_bot_id()`。
- 首段是 **平台名** 时：该平台恰好一个实例 → 自动解析到它（旧配置兼容）；0 个 → 400「还没有 bot 实例」；
  ≥2 个 → 400 并列出实例 id（**不做猜测**）。
- 入站事件 `message.inbound.data` 带 `bot_id`（`InboundMessage.bot_id`，`Option`，老适配器缺失时网关按
  `platform` 兜底）；同时带 `platform`（transport 类型）与 `chat_id`。
- 授权/事件过滤也按 `bot_id × chat_id`（`target_grants`），不再按平台名。

## 3. 修复（本次）

| 位置 | 改动 |
|---|---|
| `InboundEventParser` | 回复目标改为 `routingId + ":" + chat_id`；`routingId` 取事件 `bot_id`（兼容 `botId`），缺失/非法（`[A-Za-z0-9_-]{1,32}`）回退 `platform` |
| `ImMessageRouter.isInboundAllowed(conv, target, platform)` | chatId 逐字节相等时，首段接受 `bot_id`（事件）或 `platform`（旧配置写法）；首段是另一个 bot id 一律拒绝；2 参重载保留给 builtin（原生标识，严格相等） |
| `ConfigHealthCheck` | 不再要求首段 == 平台名：校验 `<bot_id>:<chatId>` 形态 + bot id 字符集；仅当首段是**其它平台名**（如 `platforms.qq.admin_group: discord:123`）时提示 |
| `EasyBotConfig` | 新增 `isValidRoutingId` / `isOtherPlatformName`（网关 id 规则的唯一实现，配置检查与入站解析共用） |
| 文档/示例 | `docs/manuals/bot-easybot.md`、`channel-comparison.md`、`bot-builtin-common.md`、`architecture.md`、`README.md`、`easybot.yml` 注释全部改为 `<bot_id>:<chatId>` |

## 4. 运维口径（升级 EasyBot 到多机器人版本时）

1. 后台「Bots」页确认每个机器人的 `id`（迁移命令 `easybot bots import` 生成的 id 由迁移时的平台名决定，
   本部署是 `qq_orzmc` / `feishu_orzmc` / `discord_orzmc` / `telegram_orzmc`）。
2. 插件 `easybot.yml` 三个 target 首段写该 id；`platforms.<平台>` 的 **key 仍是平台名**（插件按事件
   `platform` 找配置段）。
3. API Key 的 Target 授权按 `bot_id × chat_id` 勾选——只授权了平台名的旧 Key，在升级后**不再自动覆盖**新 bot。
4. 插件日志里若看到 `忽略未授权会话消息: target=qq:…` 而配置写的是 `qq_orzmc:…`，升级到含本修复的版本。

## 5. 已知边界（本次不做）

- 一个 `platforms.<平台>` 段只能表达一个 target；同平台两个 bot 想各自作为 PUBLIC/PRIVATE 目标需要扩展
  配置 schema（`platforms.<platform>.bots.<botId>.*`）——当前多 bot 只能靠「入站回复回到收件 bot」+ 后台授权，
  下行通知仍走单一目标。若确有需求，先提设计再改。
