# EasyBot 网关接入手册（backend=easybot，默认通道）

> **状态：现行** ｜ **最后更新**：2026-12-07
>
> 默认通道：通过自建 **EasyBot 网关服务**统一接入多平台 IM（QQ / Telegram / Discord / 飞书 / 微信）。
> EasyBot 对外暴露 REST API + WebSocket 事件推送，屏蔽各平台协议差异。
> 项目地址：<https://github.com/easyIndie/EasyBot>
> 想免网关进程直连各平台官方 API → 用内置直连：先读 [`bot-builtin-common.md`](bot-builtin-common.md)。

---

## 1. 安装 EasyBot

1. 参考 [EasyBot 官方文档](https://github.com/easyIndie/EasyBot) 完成网关服务部署
2. 启动后浏览器访问 EasyBot 管理后台（默认 `http://<部署地址>`）
3. 后台创建**客服类 API Key**（插件 ↔ EasyBot 接口鉴权），并在 Key 里勾选要收发的 Target 授权
4. 后台「Bots」页确认每个机器人的 **bot 实例 id** 与会话（消息发进群后会话列表里可复制 `<bot_id>:<chatId>`）

## 2. 获取配置值

EasyBot 的配置值**非平台原生 ID 别名**，都从 EasyBot 管理后台取：

| 配置项 | 获取方式 | 示例值 |
|--------|---------|--------|
| `api_key` | 后台 → API 密钥 → 创建「客服类」 | `eb_xxxxxxxxxxxx` |
| `admin_group` / `player_group` / `admin_dm` | 后台 → 会话管理/Bots → 复制 **Target** | `qq_orzmc:A57A920F20FC85C8…` |

**Target 格式 = `<bot_id>:<chatId>`**：

- **首段是 bot 实例 id**（EasyBot 0.0.44+ 多机器人，`bots.yaml` / 后台「Bots」页的 `id`；字符集 `[A-Za-z0-9_-]{1,32}`），
  **不是平台名**。单实例且 id 与平台名相同（旧默认）时，`qq:<chatId>` 这种平台名首段仍会被网关自动解析到唯一实例；
  多实例时必须写 bot id，写成平台名会 `400` 并返回实例列表。
- **后半段是平台可直接投递的会话标识**（QQ 为群/用户 OpenID，Telegram 为 ChatID，Discord 为频道 ID，飞书为 chat_id）。

## 3. 配置 OrzMC 对接

修改 `easybot.yml`：

```yaml
# EasyBot 连接地址（替换为你的部署地址）
api_server: 'http://127.0.0.1:8080'
ws_server: 'ws://127.0.0.1:8080'
# 客服类 API Key（从 EasyBot 管理后台获取）
api_key: 'eb-your-customer-service-api-key'
# 文本解析模式：markdown / html / none
parse_mode: 'markdown'
```

启用平台（例：同时启用 QQ 与 Telegram）：

```yaml
platforms:
  qq:
    enabled: true
    admin_group: 'qq_orzmc:A57A920F20FC85C8…'   # <bot_id>:<群会话 id>
    player_group: ''                             # 玩家群（留空降级 admin_group）
    admin_dm: 'qq_orzmc:6BF17CB596BF1D34…'       # <bot_id>:<用户会话 id>
  telegram:
    enabled: true
    admin_group: 'telegram:<ChatID>'             # 单实例且 bot id == 平台名时可省 bot id
    player_group: ''
    admin_dm: 'telegram:<用户 ChatID>'
```

> `platforms.<平台>` 段的 key 仍是**平台名**（插件按事件里的 `platform` 找配置段）；
> 段内三个 target 的首段才是 **bot 实例 id**。同一平台要接多个机器人时，本文件只能表达一个配置段——
> 插件按平台聚合 PUBLIC/PRIVATE 路由，暂不支持「一个平台段里挂多个 bot」，多 bot 请先用后台 Target 授权 +
> 入站自动回复（回复始终回到收到消息的那个 bot 实例）。

## 4. 消息路由规则

EasyBot 适配器只保留公开与管理员私聊两类路由：

```
消息发送请求（MessageEnvelope）
    │
    ├─ PUBLIC 类型 → 遍历所有已启用平台的 player_group
    │                  ↓ 为空则降级为 admin_group
    │
    └─ PRIVATE 类型 → 遍历所有已启用平台的 admin_dm
```

事件投递目标由代码固定：玩家状态、服务器状态、TNT、GeoIP 与白名单事件走 PUBLIC；
异常告警（含 GeoIP 上游异常私信）与维护失败事件走 PRIVATE。

**入站回复用事件里的 bot id**：EasyBot 的 `message.inbound` 事件带 `bot_id`（接收消息的 bot 实例 id），
插件拼 `回复 target = bot_id:chat_id`——因此**多机器人下回复一定回到收消息的那个实例**，不会串到同平台另一个 bot。
入站门槛也会同时认「配置写平台名 / 事件写 bot id」这两种等价写法（chatId 部分仍逐字节比对，另一个 bot id 一律拒绝）。

## 5. 多实例注意事项

> **⚠️ 飞书 WebSocket 多实例限制：** 飞书开放平台事件订阅为**集群模式**——同一飞书应用只随机推送到
> 一个 WebSocket 客户端。部署多个 EasyBot 实例时：
> - **方案一：单实例独占**——只启动一个实例接收飞书事件，其余实例对飞书平台 `enabled: false`；
> - **方案二：多应用隔离**——每实例注册不同飞书应用（不同 `app_id`/`app_secret`），各自独立接收。

---

## 与 builtin 通道的差异

> 全量差异、优缺点与实例多开能力见 [`channel-comparison.md`](channel-comparison.md)；下表仅速览。

| 维度 | EasyBot（本页） | builtin（平台册） |
|------|----------------|------------------|
| 会话值 | `<bot_id>:<chatId>`（bot id 来自后台 Bots 页） | 平台原生标识 |
| 网络形态 | 插件连 EasyBot（WS/REST）；EasyBot 连各平台 | 插件直连各平台官方 API |
| 微信支持 | ✅ | ❌（官方无个人/公共 API） |
| 切换 | 切 builtin 后需按新通道**重新绑定会话** | — |
