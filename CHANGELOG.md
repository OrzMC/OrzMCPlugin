# Changelog

## [1.0.32] - 2026-12-07

> **升级须知（1.0.32）**
> - **EasyBot 升级到多机器人版本（0.0.44+）的服务器请对一下配置**：EasyBot 把 bot 实例提升为路由身份，
>   `target` 首段从「平台名」变成 **bot 实例 id**（`bots.yaml` / 后台「Bots」页的 `id`，如 `qq_orzmc`）。
>   - `easybot.yml` 的 `admin_group` / `player_group` / `admin_dm` 推荐写成 `<bot_id>:<chatId>`
>     （从后台会话/Target 列表直接复制）；
>   - 同平台**只有一个** bot 时，旧写法 `qq:<chatId>` 仍可用（网关会自动解析到唯一实例），**不必**改；
>   - 同平台有**多个** bot 时必须写 bot id，否则下行会 `400`（插件日志：`EasyBot 批量发送失败 … status=400`）。
>   `platforms.<平台>` 的段名仍是平台名，不用动。
> - **`http_request_timeout_seconds` 不再能把超时压到网关窗口以下**：生效值不短于单发 15s / 批量 30s
>   （EasyBot 服务端调平台的最长等待）。配得更小只会制造「群已收到消息但日志报 409 失败」，无需手动调。
> - 无需迁移配置文件（`config-version` 不变），无数据库/世界格式变更。

### 🐛 修复
- **EasyBot 多机器人（0.0.44+）下群消息回复／`$` 指令全部失效**：EasyBot 把 bot 实例提升为路由身份后，
  target 首段从「平台名」变成 **bot 实例 id**（如 `qq_orzmc`），而插件仍用事件的 `platform` 拼回复目标 →
  - 入站门槛把合法消息当陌生会话丢弃：`EasyBot 忽略未授权会话消息: platform=qq, target=qq:A57A…`
    （配置里写的是 `qq_orzmc:A57A…`），群里发 `$h` 完全没回应；
  - 即使放行，回复也会发到 `qq:<chat>`，同平台多个 bot 时网关返回 400（`target 首段必须是 bot id`）。
  现在回复目标改为 `事件 bot_id:chat_id`（老网关无 `bot_id` 时回退平台名，单实例行为不变），入站门槛同时认
  「配置写平台名 / 事件写 bot id」两种等价写法（chatId 仍逐字节比对，另一个 bot id 一律拒绝）。
  配置健康检查也不再要求 target 首段必须是平台名（改为校验 bot id 形态 + 提示「首段写成了其它平台名」）。
  手册与示例配置同步改为 `<bot_id>:<chatId>`；排查记录见 `docs/dev/easybot-multi-bot-target.md`。
- **网关慢于客户端超时时的「假失败」**：`EasyBot 批量发送失败, targets=2, status=409`，但群里已经收到消息。
  EasyBot 服务端调消息平台最长等单发 15s / 批量 30s，而插件默认 `http_request_timeout_seconds: 3`
  （看门狗 4s）—— 服务端还在处理就判超时 → 用同一 `Idempotency-Key` 重试 → 网关回 409（同一请求进行中）。
  现在：① 生效请求超时不短于网关窗口（单发 15s / 批量 30s，配置更小只会制造假失败）；
  ② 409 归类为「结果不确定」而非失败——只记一条节流 WARN、不清零健康状态（投递以网关记录为准）。

## [1.0.31] - 2026-12-02

> **升级须知（1.0.31）**
> - **需要服务端 Paper/Folia 26.3+**：`api-version` 与支持版本一起抬到 26.3。仍在 26.2 上的服务器
>   **无法加载**本版插件（Paper 会拒载 `api-version` 高于自身的插件）——请先升服务端，或继续用 1.0.30。
> - **配置自动迁移（`config-version` 16 → 17 → 18，插件启动时自动完成，原文件先备份）**：
>   v17：`geoip.per_provider_timeout_ms` 1200 → 2000、`geoip.failure_cache_seconds` 30 → 5、
>   `geoip.providers` `[countryis, geojs]` → `[geojs, countryis]`（**仅当磁盘值仍等于旧默认**才翻，自己改过的保留）；
>   v18：新增 `geoip.history_days`（默认 30 天，0 = 关闭历史兜底）。
> - **GeoIP 登录等待上限 3s → 5s**：只影响「新 IP 首次登录」（国家码仍缓存 12h），不改配置即生效。
> - **新增数据文件 `plugins/OrzMC/geoip-history.json`**：解析失败时兜底用的「每个 IP 上次成功解析到的国家码」，
>   自动生成、重启不清空；不需要时把 `geoip.history_days` 设为 `0` 即可（文件留着也无害）。
> - **无数据库、无世界/备份格式变更**；`geoip` 之外没有配置语义变化。

### 🐛 修复
- **一次几秒的网络抖动不再把老玩家踢掉**（线上验收 `2026-12-02`）：
  `[geoip] … 解析失败（按 fail-close 拒绝）: geojs: timeout(2150ms 单源硬上限…); countryis: timeout(2150ms…)`，
  而 7 秒后同一 IP 又 `→ CN（geojs，702ms）`——两家源同时被一次 DNS/连接抖动打中（两者都在 Cloudflare 后面），
  他的 IP 几分钟前还是正常解析过的。
  - **历史国家码兜底** `geoip.history_days`（默认 30 天，0=关闭）：解析失败时用「该 IP 上次成功解析到的国家码」
    代替，照旧过白名单（键是 IP 不是玩家，比 `fail_open` 安全得多）；`plugins/OrzMC/geoip-history.json` **重启不清空**
    （旧版误踢正是「刚换版本重启、内存缓存为空」）。日志：`[geoip] … → CN（历史记录 3 天前，本次解析失败: …）`
  - **启动预热**：插件启用后后台打一次真实查询——出口异常在启动日志就能看到（`预热失败`），
    且重启后首个登录不再吃 1.6~1.7s 冷启动延迟（测服实测首个请求 1.6s、稳态 0.6s）。
- **GeoIP 解析不再把正常玩家踢掉**（地区限制开启的服务器）：线上日志坐实（`2026-12-01`）
  `[geoip] … 解析失败（按 fail-close 拒绝）: countryis: TimeoutException; geojs: HttpConnectTimeoutException`，
  根因是**单源超时从来没真正生效**：`per_provider_timeout_ms`（1200）只设了 JDK 的连接/请求超时，
  真正卡住它的是 `AsyncHttp` 的看门狗（`1200 + max(1000, 10%) = 2200ms`）——主源一卡就吃掉 2.2s，
  登录决策预算（3s − 400ms = 2600ms）只剩 **400ms** 给兜底源，连一次冷握手都不够，于是「多源兜底」
  在最常见的「主源慢」形态下等于不存在。
  - **默认链换成 `geojs → countryis`**：在生产主机容器内用插件同参数各打 40 次冷连接——
    `geojs` 40/40（p50 614ms / p95 645ms）、`countryis` 40/40（p50 706ms / p95 735ms，且对
    Cloudflare/Quad9 等 anycast 段直接返 404）、`ipwhois` 只有 36/40（4 次 connect timeout）→
    把更快且不返 404 的 `geojs` 放到链头，`ipwhois` 继续不默认启用
  - **单源硬上限**：每次尝试加 `orTimeout(单源超时 + 150ms)`，单源耗时真的是配置值；兜底源拿得到完整预算
  - **预算重算**：决策窗 3s → 5s，单源默认 1200 → 2000ms（冷连接实测 0.7~1.0s，1.2s 没余量）
  - **简易熔断**：同一源连续失败 2 次 → 1 分钟内排到链尾，不再每次登录先白等它一个完整预算
  - **失败缓存 30s → 5s**：30s 内重连必然失败，观感就是「连续几次解析失败」
  - **可观测**：成功也打 INFO（此前主源命中只打 FINE，两天日志里只有 2 行，成功率根本统计不出来）；
    硬上限超时单独措辞（`timeout(Nms 单源硬上限：DNS 或连接建立卡死)`）
  - **通知去重**：fail-close 拒绝只发一条 `geoip_unverifiable`，不再额外发 `exception_alert`（同一次失败报两遍）
- **IM 空闲期不再「心跳静默超时」误重连**（issue #610）：
  - **判活口径**：WS 控制帧 ping/pong 现在计入入站活性（此前只算文本/二进制帧），空闲期不再被误判死亡；
  - **窗口可配**：新增 `im.yml → platforms.<qq|feishu|discord>.heartbeat_timeout_seconds`（秒，默认 0 = 自动
    = 3 × 心跳周期），回帧慢/链路会回收长连接的环境可放大；
  - **日志可读**：超时那行改为「实测静默时长 / 窗口 / 本轮已发心跳数 / 累计入站数」，同一段不稳定期
    只第一条 WARN、后续降 INFO；连接稳定后打一行「结束静默重连期」；
  - **可观测**：飞书建连现在打 `[feishu] 长连接已建立（心跳 Xs，静默窗口 Ys）`——此后
    「[feishu] READY 0 次」不会再被误读成“从未连上”（飞书协议本身没有 READY 事件）。
  - **排查提示**：issue 报告里的 `92811ms / 270000ms` 是**窗口阈值**（3 × 心跳周期），不是实测静默时长。
- **IM 网关不再「握手停滞就永久挂在 CONNECTING」**（issue #616）：Java-WebSocket 的 `connect()` 是**非阻塞**的，
  库的 `connectTimeout` 只管 `socket.connect()`——TLS 握手 / HTTP Upgrade 响应被对端或中间设备丢包时，库自己的
  握手线程永久阻塞，**既不会 `onOpen` 也不会 `onClose`/`onError`**，状态机于是永远停在 CONNECTING：
  不重连、不发心跳、一行日志都没有（实测 4 分钟无输出，只能重启进程）。
  - **建连看门狗**：`connect()` 返回后按 `connect_timeout`（默认 15s）起超时任务，届时仍未 OPEN 就判失败——
    打一条说明「TCP/TLS/WS 握手未完成」的 WARN、关掉底层连接、按失败退避重连；
  - **显式 connect timeout**：`WebSocketClient` 改用 4 参构造，不再落进「2 参构造 = 0 = 无限等待」的坑；
  - **失败路径补收尾**：`connect()` 抛异常时关闭底层连接（否则漏 fd），日志改为「建连失败（将退避重连，超时窗口 Nms）」。
- **IM 入站断流现在可现场判读**（issue #616）：出站正常、入站一帧不来的长连接（TCP 仍 ESTABLISHED）此前只能翻日志猜；
  - **`/config im status` 增「网关诊断」段**：每平台一行 `状态 | 远端地址 | 入站帧 / 已发心跳 | 静默秒 | 本段静默重连 | 同址零入站 | 重连尝试`——
    **已发心跳 > 0 而入站 = 0** 即「出站正常、对端或链路不回」，入站 > 0 但静默超窗则是定时任务被拖住；
  - **同址零入站累计与提示**：仅当本轮连接一帧未收时按对端地址累计，连续 3 次额外给 WARN（指向排查手册）
    并**抬高重连退避**，不再「5s 重连 → 重鉴权 → 再断流」地刷平台配额；
  - **稳定性不再掩盖问题**：连接活过稳定窗口但**从未收到入站帧**时不再清零静默计数（此前每轮都把自己的可疑模式重置掉）；
  - 排查手册 `docs/dev/im-inbound-stall.md`（判读表 + 三条宿主实验 runbook）+ 参考探针 `scripts/dev/im-longlink-probe.py`。
    注：`SO_KEEPALIVE` **未做**——Java-WebSocket 1.6.0 下自定 socket factory 会让 `wss` 跳过 TLS 包装，原因写在手册里。
- **连上却「一帧都收不到」的连接不再白等 270 秒**（issue #616）：实测 55 次飞书静默里有 30 次是
  「握手成功、入站 0 帧」，这类连接不会自行恢复。现在连接建立后连续发出 2 次心跳仍零入站
  （飞书 180s / QQ 60s / Discord 约 82s）即判失败重连，并同样计入「静默次数 / 同址静默」；
  **仅在使用默认窗口时生效**——显式配了 `platforms.<id>.heartbeat_timeout_seconds` 的环境完全按配置走；
  日志给出 `连接后零入站，提前判失败（已发心跳 N 帧但仍零入站（静默 …，远端 …））`。
- **IM 长连接的远端地址会随重连漂移**（实测一晚 43 个不同边缘 IP）：同一 `heartbeat_timeout_seconds`
  下有的边缘「零入站」、有的能正常收发，排查时以「远端 + 入站帧数」两个字段一起看，别只看静默时长。
- **同世界二次 `$o`/`$b` 不再"没有回执"**（issue #588）：进度回调在 `Done` 事件的 `current/total` 为 0 时
  （世界已优化过、无待处理区块）提前返回，导致用户只看到"正在优化地图，请稍等......"、没有完成行。
  现在 `Done` 阶段无条件下发完成回执（空计数器按 100% 渲染）。同时取消 E2E 里"`$o` 需要全新世界"的跳过
  ——世界复用也必须出完成回执，成为该缺陷的回归护栏。

### 🔧 工程 / CI / 配置
- **备份库 `backup-core` 0.3.1 → 0.3.2（`$b` 备份行为变好）**：
  - **损坏 region 不再静默消失**：无法解析的 region 及其 `entities`/`poi` 兄弟文件，非原地备份时改为
    **原样复制到输出并记录错误**（此前该 region 会从备份里缺失——一个「以为备了、其实没备」的坑）；
  - 库 API 适配：`FilterOptions` 新增 `extraPatterns`（可注入自定义保留模式），插件改用
    `OptimizerRequestBuilder` 的离散 setter 而非位置构造，语义不变、对后续参数变化免疫。
- **配置体检不再为「不参与运行」的配置叫警**（issue #610 顺带发现）：`im.backend: builtin` 时 EasyBot 根本不
  建连，`easybot.yml` 的 `api_server`/`ws_server` 明文也谈不上“apiKey 明文传输”（根本不发），但仍被建议改用
  加密协议——空服巡检里这类噪声会把真问题挤出去。现 builtin 下跳过「运行时才相关」的建议（apiKey 明文、
  必须配 `api_server`/`ws_server`/`api_key`、会话绑定群未配），**结构与格式校验照旧**（写错了切回 easybot 会炸）。
- **新增两个 PR 门禁 E2E 任务（行为变更：PR 检查项变多）**：
  - `e2eLocalPerm`（PR job `e2e-perm`）：真实 Paper + 真实 LuckPerms，default/member/builder 三档账号 + op 对照，
    逐档断言 OrzMC 命令的放行/拒绝（`/rank` 组名、`/apply` 可申请项、`/portal` 可见性、`/orzdebug` 受理）。
  - `e2eLocalPortal`（PR job `e2e-portal`）：用真实客户端建 4×5 下界门 → 召唤村民 → 断言「门结构合法 / 过门前在场 /
    过门后原维度消失 / 抵达地狱维度 / 产物已清理」，守住 `EntityPortalEvent` 必须放行的边界（此前只有人工脚本）。
  - 两项默认**不阻断合并**：需 owner 把它们加入分支保护 required checks 才成为硬门禁。
- **服务端基线 26.2 → 26.3**：`paper_api_version=26.3.build.251-stable`、`plugin_debug_server_version=26.3`、
  `plugin_support_paper_versions=26.3`、`paper-plugin.yml api-version: 26.3`。
- 集成测试 MockBukkit `mockbukkit-v26.2:4.117.0` → **`mockbukkit-v26.3:4.120.0`**。
- 适配 26.3 API：测试桩 `TestRegistryAccess.StubBlockType` 补 `getInstrument()`（26.3 给 `BlockType` 新增了该抽象方法）。
- 26.3 真机自举实测：`foliaSmoke` 12 条断言、`e2eLocalPaper` 13 条断言（含 `$b` 备份 + `$o` 优化）全绿；
  升级前一轮为 26.2，对比口径一致。

## [1.0.30] - 2026-11-04

> **升级须知（1.0.30）**
> - **无需手动迁移**：`config-version` 15 → 16 由插件启动时自动完成（原文件会先备份，新增 3 个 `geoip.*` 键）。
> - **行为变化（通常是你要的）**：① `$b`/`$o` 的进度/完成/坏块提示**只回发起命令的那个会话**，不再广播到
>   其它已绑定的群；② `$w` / `$v l` 不带页码时最多自动发 5 页（末页给提示，用 `$w <页码>` 看其余）；
>   ③ GeoIP 默认查询源改为 `countryis → geojs`（`ipwho.is` 移出默认链，需要时在 `geoip.providers` 加回）。
> - **地区限制策略不变**：仍是 `fail_close`。`geoip.fail_open` 只是调试/应急开关，**不建议**用它换可用性
>   （网络受限请见 [`docs/manuals/geoip-restricted-network.md`](docs/manuals/geoip-restricted-network.md)）。

### 🔧 工程 / CI / 配置
- **config-version 15 → 16**：本版新增 `geoip.providers` / `geoip.per_provider_timeout_ms` /
  `geoip.failure_cache_seconds` 三个键（GeoIP 多源），按 `docs/dev/config-schema-governance.md` §3.1
  抬版本；老装启动自动补键并备份原文件，无人工迁移。代码侧对缺键有同值兜底，不补键也能正常运行。
- **`publish.yml` 加 `workflow_dispatch` 手动兜底**（`dry_run` 默认 true）：tag 被 `paths-ignore` 吞掉
  或流水线中途失败时可手动重跑（`gh workflow run publish.yml --ref <tag> -f dry_run=false`）。
- `gradle/actions` 6.4.0 → **6.4.1**（官方安全修复）。
- 清理 `WorldMaintenanceService.backup` 的死参数 `notifyCompletion`（#540 引入、#550 后已无调用方）。
- CHANGELOG 合并重复的 `[Unreleased]` 小节（两次并行插入各带了一个标题）。

### 🐛 修复（`$b`/`$o` 完成通知串台到其它平台 + 坏块提示未本地化）
- **完成通知不再全局广播**：飞书群发 `$b`，完成后 QQ 群也收到同一条「地图备份 完成」——原因是完成通知走了
  `notifier.event`（PUBLIC = 所有已绑定公开会话）。现改回**只回命令来源会话**：谁发起回给谁，多平台互不串台。
  QQ 长任务回执的送达仍由「按来源消息接收时刻预判窗口 + 超窗改主动消息」保证（不依赖广播）。
- **坏块跳过汇总走语言包**：`（备份含 N 个损坏区块…）` 原本硬编码中文，英文/飞书群看到的是中文；
  新增 `maintenance.cmd.chunk_summary`（zh/en，含 `{mode}`/`{count}` 占位符）。
- 定时备份（`maintenance.backup_interval_hours`）行为不变：通知只进服务器日志。

### 📚 文档（GeoIP 网络受限机房的推荐配置，fail-close 策略不变）
- 新增 `docs/manuals/geoip-restricted-network.md`：出海受限/第三方不可达时的**不出卖安全**做法——
  自建 `country.is`（开源，Docker）→ 指向自有域名、调 `providers` 顺序、调单源超时；
  明确说明 `geoip.fail_open: true` **不是可用性开关**（它会把「地区未验证」的玩家放进来，等于地区限制失效）。

### 🐛 修复（GeoIP 解析不可靠 → 正常玩家被踢：#538）
- **多源兜底**：`geoip.providers`（默认 `geojs → countryis → ipwhois`，均 HTTPS、免 key）依次尝试，
  首个拿到国家码的胜出。此前只打 `get.geojs.io` 一家，上游超时即落进「解析失败」分支——
  fail-close 下就是**把正常玩家踢掉**（线上实测：同一玩家 14:24 被拒、14:25 重试才进来）。
- **总预算卡在登录决策窗内**：每源超时 `per_provider_timeout_ms`（默认 1200ms），
  总预算 = 决策窗 3s − 400ms 余量；预算耗尽立即失败/切换，**不会因「多试几家」把窗口撑爆**。
- **失败短缓存**：新增 `geoip.failure_cache_seconds`（默认 30s）——上游抖动时同一 IP 不再反复重试
  （否则把第三方配额打光、恢复更慢）；成功结果仍缓存 12h，失败绝不做长缓存。
- **可观测**：`[geoip] <ip> → CN（主源失败，兜底源 countryis，180ms）`、
  `[geoip] <ip> 解析失败（按 fail-close 拒绝）: geojs: HttpTimeoutException(timeout); countryis: HTTP 503; …`
  ——逐条 provider 失败原因一次打全，排障不必再猜是超时/限流/空响应。
- **默认链改为 `countryis → geojs`**（原 `geojs → countryis → ipwhois`）：`country.is` 免费且明确允许商业使用、
  无配额、数据每日更新、开源可 Docker 自托管；`ipwho.is` 免费额度有限且商业条款需自查，**移出默认链**
  （仍需时在 `geoip.providers` 显式添加）。三个源都无需 API key、无需付费。
- 配置校验：未知 provider 名、超时越界、失败缓存越界都会进启动健康报告（写错不会静默只用默认链）。

### 🐛 修复（`$b`/`$o` 完成通知进群 + 命令“静默无回执”）
- **维护类长任务的完成通知改走主动群通知**：`$b`/`$o` 完成后由 `notifier.event` 发群（与**失败**通知同构），
  不再依赖命令回执（QQ 被动回复窗口 5 分钟，25 分钟的备份回执必然被拒收——见平台层修复）。
  定时备份（`maintenance.backup_interval_hours`）保持只进服务器日志，不打扰群聊。
- **忙碌时不再静默**：备份/优化进行中再次触发 `$b`/`$o`，立即回「已有备份/优化正在进行，请稍后再试」
  （旧实现 `runExclusive` 互斥时直接 return，用户什么回执都收不到）。
- **异步失败变显式回执**：`$l`/`$w` 的异步列表渲染异常时补一句「获取列表失败，请稍后再试」，
  不再只打 `SEVERE` 日志。
- **`$p`/`$v y|n` 加 60s 总超时**：LP 侧每次调用有 3s 超时，但排队/异常路径仍可能永不完成——
  超时即回失败，避免「发了命令永远等不到反馈」。
- **`$w`/`$v l` 自动分页上限 5 页**（可显式 `$w <页码>` 查看其余）：一次入站的全部页面都是同一条源消息的回复，
  超出 QQ 被动回复配额（群 5）的部分会降级为主动消息、吃掉群级主动频控（1000 条/天）；
  超限页改为在最后一页追加提示，不再一次性刷十几页。
- 文档：`docs/dev/qq-passive-reply-expiry.md`（事故经过 / 根因 / 修复 / 验收）；`docs/features.md` §7.3 同步。

### 🐛 修复（`$b`/`$o` 完成通知丢失：QQ 被动回复窗口越界）
- **`40034005`（`回复消息msg_id已过期`）未被识别**：被动回复窗口（群 5 分钟 / 单聊 60 分钟）过后，命令回执被平台拒收，
  但插件原本只把 `40034128` 当「被动通道被拒」，于是**只打一条 WARN 就把消息丢掉**（线上表现：25 分钟的 `$b` 备份成功、群里零通知）。
  现在 `40034128` / `40034005` 统一视为「平台明确未投递」→ 改用主动消息重投一次（不会重复通知）。
- **窗口预判（发送前而非报错后）**：回执携带来源入站消息的接收时刻（`QqReplySink.sendReply(..., receivedAt)`），
  窗口余量不足（群 >4 分钟 / 单聊 >59 分钟）时**首发直接走主动消息**，不再发一次注定失败的被动回复；同一入站消息只打一条 INFO。
- **`msg_seq` 序号表按时间淘汰**（不再整体 `clear()`）：清空会让仍在窗口内的 `msg_id` 的 `msg_seq` 从 1 重来，
  被平台判重（`40054005`）而丢消息；现改为先淘汰超过最宽窗口（单聊 61 分钟）的条目，仍超限则淘汰最旧的一半。
- 文档：`docs/manuals/bot-qq.md` §7 补齐 `40034005` 与窗口预判说明。

## [1.0.29] - 2026-10-05

### 🐛 修复（集合键默认值变更无法自动翻新老装）
- **默认值翻转表泛化为版本门控**：`LegacyDefaultFlips` → `DefaultFlips`，`FlipSpec` 增加 `changedInVersion`，
  翻转表对所有 `config-version < LATEST` 的安装执行（不再只对 legacy 生效）；schema `config-version` 14 → 15。
- **补登此前缺失的默认变更**：`guard.blocked_commands` 旧 7 项（op/deop/publish/seed/reload/plugman/stop）
  → `op/publish/seed`（#658ac7e 早于 v10 框架，归入 v10 收编）；`entity_teleport_whitelist` 16 → 17 项。
- 治理文档 §3.3 重写为「默认翻转表版本门控」；`ConfigUpgraderTest` 增可信中间版本（v14）翻新/自定义保留用例。

### ✨ 实体传送豁免新增矿车
- `entity_teleport_whitelist` 增补特殊键 `MINECART`（按接口判定，覆盖普通/箱子/熔炉/TNT/漏斗/刷怪笼/命令方块矿车
  共 7 种变体），默认白名单 16 → 17 项；config.yml / features.md 同步。

### 🐛 修复（tnt.whitelist 旧默认占位）
- 补登 `tnt.whitelist` 旧 3 区域占位默认的翻转条目（v10 收编），legacy 老装升级后自动翻为空列表（全图禁止）；
  自定义区域保留不覆盖。

### 🧹 配置精简（最小可用）
- 删 `easybot.yml` 未实现的 `wechat` 平台块（全仓 0 处业务引用、无 builtin 适配器）与顶层 3 个 legacy 回退键
  （`cmd_prompt_char`/`discord_server_link`/`qq_group_id`），`BotConfig` 收敛单一事实源（config.yml `bot:` 段）。
- 收敛 easybot HTTP/WS 重试旋钮 10→6：删 `ws_jitter_percent`/`ws_stable_reset_ms`/`ws_message_log_*`
  下沉为代码固定默认（抖动 10%、稳定重置 20000ms、移除 WS 消息日志调试特性）。

## [1.0.28] - 2026-10-03

### 🐛 修复（main→develop 反向同步 ok 分支不可达）
- **同步预检 `VERDICT=ok` 被误判为"需人工处理"**：`main-develop-sync.yml` 的 `case` 里 `manual|*)` 含 `*` 兜底却排在 `ok)` 之前，
  导致预检通过（退出码 0）仍走人工分支并 `exit 1`（2026-09-13 发版实测：CHANGELOG 归拢提交无法自动同步回 develop）。
  修复：把 `ok)` 前移到兜底之前，并在 workflow 内注明该分支顺序陷阱。

### 📺 视频系列（新增：宣传短片 + 功能分集脚手架，零产物可重生成）

- **仓库策略**：`videos/` 只跟踪**源与工具**（`episodes/*.yml` 唯一事实源、`tools/*` 生成器、`brand` 与系列文档）；
  产物（SRT / 卡片 / TTS 样音 / 成片 / 原始录屏）一律**不入库**，随时可由 `make.sh <epNN\|all>` 重建
  （`.build/` 已 gitignore；`verify.sh` 校验零产物 + 源约束 + **幂等**，两次生成逐字节一致）
- **分集规格**：EP0 宣传短片（≤90s，聚焦三大卖点）+ EP1–EP25 功能分集（**一集一个功能点**，单集**硬上限 180s**，
  目标 120–150s）；时长 / 语速（3.4–5.2 字/秒）/ 镜头与信息点上限 / 字幕行宽与单句时长 / facts 与文档锚点 /
  隐私六类约束进 CI 门禁（`VideoScriptConsistencyTest`）
- **迭代更新机制**：`coverage.yml`（功能点↔集号）+ `affected-episodes.py`（L1 换字幕不重录 / L2 单镜重录 +
  该集重合成 / L3 加集或归档）+ `status.md` 过期看板 + `UPDATE.md` 单集 SOP；功能 PR 只**非阻塞**提示影响，不拦合入
- **已落地**：EP0/EP1 源与全套工具链（#482/#483 的源部分）；成片待录屏合成；发布矩阵
  16:9 → B站/YouTube/官网/Hangar+Modrinth，9:16 ≤60s → 抖音/视频号/QQ 频道；总纲 #481

### 📺 视频系列简化（V1 宣传 + V2 上手 + 短视频库，2026-10-02）

- **从 26 集课程简化为「2 旗舰 + 按需短视频库」**：EP0–EP25 功能分集改为 **V1 宣传短片（≤90s）** + **V2 快速上手（≤180s，承接 #128）**；其余功能不单独排产，按需从主片素材剪 9:16 ≤60s 切片。
- **已有资产全保留**：EP0 源 = V1、EP1 源 = 短视频库 B1（已备源不排产）；工具链 / 品牌 / 零产物门禁 / `affected-episodes` 影响检测不变，`coverage.yml` 映射收敛为 V1/V2/B1。
- **门禁同步**：`VideoScriptConsistencyTest` 由「26 集」改为「3 项（V1/V2/B1）」。

### 📺 视频系列再精简（只留 2 条 + 工具链，2026-10-02）

- **删除非必需内容**：短视频库源 `ep01-bot-commands.yml`、归档长稿 `archive/`、影响检测 `coverage.yml` + `tools/affected-episodes.py` + `UPDATE.md`。
- **只留最小集**：V1（`ep00-promo.yml`）+ V2（待建 `ep25-quickstart.yml`）+ 工具链（make/build-episode/build-cards/tts-preview/verify）+ 品牌 + 录制清单 + 看板。
- **门禁同步**：`VideoScriptConsistencyTest` 删除「覆盖映射完整」测试（不再依赖 coverage.yml）；`build.yml` 删除非阻塞 `video impact` 步骤；PR 模板删除「视频影响」勾选。

### ✨ 配置与安全（#504 / #505）
- **单区块实体上限豁免装饰类实体**：新增 `exploit_hardening.entity_count_exempt_types`（默认 8 项：画 / 物品展示框 / 盔甲架 / 花盆 / 告示牌等），装饰实体不再误计入单区块实体上限导致无法放置；config.yml 显式列出默认值 + `ConfigResourceSmokeTest` 漂移守卫。
- **集合键空值语义统一为二维模型**（空值轴 × 默认轴，消除例外）：键缺失 / null → 默认态；显式 `[]` / `{}` → 空（不回退）；整表 / 逐键 / 无默认三类默认轴 + 无默认键缺失告警（`geoip.allow_country_code`）。

### 🔧 CI / 自动化（#506 / #507）
- **approval-gate 审批门禁**：可信作者（owner / dependabot / github-actions）PR CI 绿即可自动合并，外部真人 PR 仍需 review 通过；配套 `docs/dev/repo-automation.md`（ruleset 设置 + 回滚步骤）。
- **dependabot minor/patch 分组**：`gradle-minor-patch` / `actions-minor-patch` 减少 PR 数与重复，major 单列。

### 📚 文档（#514 / #517）
- **故障排查**：新增 `docs/troubleshooting.md`——Paper 启动期 console NPE 判定（上游 #13580，非插件问题）。
- **文档精简**：57 → 41 个 Markdown；删除 `e2e/reports/` 生成产物与历史快照，合并为 `docs/reports/README.md` 单一索引；`e2e/reports/` 加入 .gitignore。

## [1.0.27] - 2026-09-13

> 本版为**功能版本**：新手指南书配置格式 v2（一眼可懂：一行一句话、一页一个列表 + 3 个记号）与旧 `content:` 格式的**启动自动迁移**（备份 + 回读校验 + 幂等），并补齐 guide_book 健康校验与文档一致性 CI 门禁；同批含 IM/QQ 出站异步化、QQ 被动回复配额降级主动消息、入站消息去重与密钥门禁加固。

### ✨ 新增（新手指南书配置格式 v2：一看就懂）
- **guide_book.yml 简化格式**：一行 = 一句话、一页 = 一个 `-` 列表，样式/链接只需 3 个记号
  （`**粗体**` / `<u>下划线</u>` / `[文字](https://地址 '悬停提示')`），告别 `text:`/`link:` 双层嵌套、
  `content` 键双重含义与藏在条目里的 `page_break`；需要颜色时用 `text:`/`link:` 全写法（简写可混用）。
  3 分钟上手手册：[`docs/guide-book.md`](docs/guide-book.md)
- **旧 `content:` 格式完全兼容**：两种格式都可读；解析失败时按纯文本兜底（内容不丢）并给出**页号/行号**定位的日志告警

### ✨ 新增（guide_book 旧格式自动迁移 + 健康校验 + 文档一致性门禁）
- **旧 `content:` 格式启动自动迁移为 v2**：备份 `guide_book.yml.bak` → 生成带速查注释的新文件 → **回读校验**
  （新文件解析后必须与迁移前逐页逐行一致）→ 同目录原子写；任一步失败/不一致即**放弃迁移并保留原文件**（只记日志）。
  幂等：已是 v2 则零动作（不重写、不刷备份）
- **修复启动回写抹掉 guide_book.yml 注释**：移除 `guide_book.yml` 的空 `setDefaults` 调用（其副作用是
  `saveConfig` 回写，而 `YamlConfiguration` 不保留注释）——服主手写的注释/文档头不再被启动流程清空
- **guide_book 段进入配置健康检查**：`enable`/`title`/`author` 类型 + 解析器同口径问题（含**页号/行号**）
  统一在启动告警中列出
- **文档一致性测试（防漂移）**：`GuideBookDocsConsistencyTest` 钉死「手册 `docs/guide-book.md` 的规范示例块」
  「内置模板 `guide_book.yml`」「迁移产物头部注释」三者可解析且覆盖 3 个记号 —— 以后改格式不改文档/模板会直接挂 CI

### 🐛 修复（guide_book 看着支持其实不支持的坑）
- **颜色口径统一**：命名色（`red`/`AQUA`）与 `#RRGGBB` 均生效；非法值忽略并告警（原先命名色静默失效）
- **空值不再抛异常**：`bold:` / `color:` 写空值时不再因拆箱/解引用 NPE 导致 `/guide` 报错（样式模型改为不可变记录，解析期兜底）
- **未知条目不再产出空行**：无法识别的行不再"日志说跳过、实际仍入列"（改为跳过或纯文本兜底 + 可定位告警）
- **超上限降级而非报错**：单页 1024 字符 / 100 页超限时省略末尾内容并告警（避免 Paper 侧校验直接抛异常）
- **解析结果进程内缓存**：删除"每次 `/guide`、每个新玩家进服都读盘 + 全量 YAML 重解析"的路径；
  `/orzmc config reload`（或 `reload guide_book`）触发缓存失效，编辑即改即生效

### 🐛 修复（QQ 被动回复配额导致分页消息丢失）
- **配额用尽自动降级为主动消息**：同一入站消息的被动回复超过官方上限（群 5 / 单聊 4）后，后续消息不再被平台以 `40034128` 拒收，
  而是自动改走主动通道 —— 修复 `$w` / `$v` 列表分页、长文分段、提示+正文组合等「一次入站发多条」流程**只发出前几条**的问题
- **`40034128` 拒收兜底重投**：被动通道被平台拒（未投递）时改用主动消息重投一次（确定性失败才重试，不违反 D7，不会重复通知）
- 越限 WARN 改为**同一 `msg_id` 只打一次**（原实现每超限一条打一次，长列表会刷屏）

### 🛡️ 修复（main→develop 反向同步自动化加固）
- **同步 PR 合并前预检**：新增 `scripts/sync-preflight.sh`（空转 / 破坏性删除 / 合并冲突三类判定）并接入 `main-develop-sync.yml` ——
  只有预检 `VERDICT=ok`（有净内容、无删除、无冲突）才推送并 enable auto-merge；`skip`（树相同）不建 PR；
  `manual`（冲突或会删除 develop 内容）**撤销 auto-merge 并留言人工**
- **陈旧同步 PR 自动清理**：内容已一致（里程碑合并后常态）时，自动关闭遗留同步 PR（先 `--disable-auto`）并删除 `sync-content` 分支
  ——修复 #467 暴露的缺陷：里程碑把 main 内容带回 develop 后，此前遗留的同步 PR 仍带着 auto-merge 挂着无人处理
- 修正同步分支构建流程中的两处脚本缺陷（`git push --repo` 非法参数导致分支删不掉；评论体 `\n` 不换行）

### 🔒 安全（私钥泄露处置 + 门禁补强）
- **删除被公开提交的 SSH 私钥对**：`# 查看公钥（下面要用的那串）：`（私钥，ed25519 `SHA256:fB5lwi…imWk`）与配套 `.pub` —— 2026-09-09 经 #415/#432 进入 main/develop 与 tag 1.0.25/1.0.26（仓库为 public）。**⚠️ 该密钥必须视为已泄露：请立即在 authorized_keys/服务器/面板移除并重建密钥对**（GitHub Deploy Key 已确认未使用它）
- **新增密钥门禁（防复发）**：`scripts/check-secrets.sh` 扫描已跟踪文件中的私钥/凭据高信号模式，接入 Gradle `check`（→ CI `build` 与本地 `./gradlew check` 均会执行）；`.gitignore` 补 `*.key`/`*.pem`/`id_ed25519*`/`.env`/`server.properties` 等，并**屏蔽以 `#`/引号开头的误操作文件名**（本次事故文件名即此类）
- **测试夹具去真实化**：把测试/文档中的**真实 QQ 群 openid** 替换为合成值（该值自 2026-09-04 起被当作示例提交，公开仓库不应携带真实平台标识）
- 新增 `docs/dev/security-incidents.md`（事故记录 + 处置 SOP + 历史重写决策表）；`AGENTS.md` 增「敏感信息红线」小节

### 🐛 修复（未绑定会话绑定提示被全局节流吞掉）
- **未绑定会话日志改为按会话节流**：此前用单处理器全局时间戳（30s），窗口内**只有第一个**未绑定会话能打印可复制绑定命令，其后（如管理群、管理私聊）的提示被吞，管理员会以为"绑定不上"——现改为按 `target` 各自计时（同一会话 30s 内只提示一次，不同会话各自提示），并在提示尾部指明"其他未绑定会话见 `/config im status`"。四平台（QQ/飞书/Discord/Telegram）统一修正，文档同步（`bot-builtin-common.md §8`）

### ✨ 新增（长消息分段 D2 + 授权模型定稿 A + QQ 上限实测工具）
- **出站长文本分段（D2）**：单条超过平台上限会被平台**整条拒绝**（= 通知丢失），现按平台口径自动分段发送：Telegram **4096 字符**、Discord **2000 字符**（均官方值），QQ 按 **UTF-8 字节**（官方未公开数字，默认 3000，`im.yml → platforms.qq.max_text_bytes` 可调，0=不分段）；飞书文本上限 150KB（实际无需分段）。切分优先换行/句末（不切碎多字节字符）；最多 5 段（QQ 受“被动回复最多 5 次”约束），超出**截断 + WARN**（宁少发并告警，不让平台整条拒收）。新增 `TextChunker`（按字符/字节两种口径 + 码点安全）
- **QQ 单条文本上限实测（2026-09，真机）**：群主动消息 **ASCII 96KB / 中文 150KB 均返回 200 且投递成功**（撤回 API 亦验证可用），远高于此前采用的社区口径（3KB）→ QQ 默认 `max_text_bytes` 由 3000 改为 **32768（仅防御性上限，0=不分段）**，避免正常长通知被无谓拆分；官方仍未公开该数字（仅错误码 40054007），复测工具见 `docs/dev/qq-text-limit-probe.sh`
- **实测附带结论：openid 按 app 隔离**（同一群在不同 app_id 下 openid 不同）——更换机器人后必须重新绑定，否则投递报 `11255 请求的资源不存在（用户/群已注销）`；已补入 `docs/manuals/bot-qq.md`
- **QQ 上限实测探针**：`docs/dev/qq-text-limit-probe.sh` —— 用真实凭据在测试群按档位探测 `40054007`，并对比 ASCII/中文得出平台按字节还是字符计量，直接给出可固化数字
- **授权模型定稿（D1=A 保持现状）**：文档显式写明“平台会话角色 ∧ 已绑定会话 = 管理命令权限”，并列出风险前提（任意已绑定玩家群的平台群主/群管 = 服务器管理员，可执行 `$e`/`$w`/`$b`/`$o`/`$r`/`$d`/`$v`/`$p`）与三项缓解建议（专用管理群、加严 `guard.blocked_commands`、审计巡检）；代码行为不变（与 EasyBot 通道语义一致）
- 文档同步：`docs/manuals/bot-builtin-common.md`（能力边界 + 新增 §8 授权模型）、`docs/manuals/bot-qq.md`（分段与长度配置）、`im.yml` 模板新增 `platforms.qq.max_text_bytes`

### 🐛 修复（QQ builtin 按 2026-09 官方规格对齐）
- **被动回复补 `msg_seq`（确定性 bug）**：官方《群聊/单聊消息》要求被动回复携带 `msg_seq`，且“相同 `msg_id` + `msg_seq` 重复发送会失败”（40054005 消息被去重，默认 1）——此前 `QqSender` 只发 `msg_id`，导致**分页列表等对同一条入站消息的第 2 条回复起被平台判重丢弃**（典型表现：`$w` 多页只收到第一页）。现按 `msg_id` 维护递增序号（1,2,3…）；并新增官方次数上限（群 5 次 / 单聊 4 次，超限 40034128）的明确 WARN
- **token 失效判定校准**：实机探测当前失效响应为 `401 {"code":11244,"message":"AccessToken无效或过期"}`；此前把 **11242** 也归为 token 失效，但官方现表中 11242 是“校验 token 失败（系统错误，可重试一次）”——会白白强制重换令牌；现收窄为 `401 / 11244 / AccessToken无效或过期`（旧文案保留兼容）
- **WS 关闭码按现行错误码表重写**：旧实现只看 `4004`（现表已不列，属老版本），真遇 token 失效时可能不触发刷新；现按官方表区分：4006/4007（session 无效/seq 错）→ 清 session 全量 re-identify；4009（连接过期）→ resume；**4013/4014（无效 intents / 无权限）与 4914/4915（机器人已下架/已封禁）→ 直接 FATAL 不再无效重连**；其余退避重连
- **鉴权域名对齐官方文档**：默认 `authBase` 由未文档化别名 `https://bots.qq.com` 改为文档域名 **`https://api.bot.qq.com`**（2026-09 实测两域名均可用，仅移除对别名的隐含依赖，仍可配置覆盖）
- **心跳首帧 `d` 按规格传 null**（官方：首次连接传 null；此前发 `0`）
- 文档同步：`docs/manuals/bot-qq.md` 能力边界改为**现行官方数字**（被动窗口/次数、主动消息频控 60qpm + 1000 条/群/天、长度上限官方未公开、URL 40054010）；`docs/dev/im-gateway-inhouse.md` R7/I2 状态更新

### 🐛 修复（builtin IM 出站稳定性与排障）
- **HTTP 超时异常不再被外层看门狗盖住（`AsyncHttp`）**：看门狗预算此前与单次尝试的 `HttpRequest.timeout` 同时到期，抛出的 `java.util.concurrent.TimeoutException`（无 message）会盖住 JDK 阶段化异常，日志无法区分「连不上」（`HttpConnectTimeoutException`，查网络/代理/IP 白名单）与「连上无响应」（`HttpTimeoutException`，可考虑重试）。现看门狗追加 ≥1s/10% 余量，保证单次尝试自身超时先抛（响应线上 QQ builtin 投递超时排障）
- **QQ 投递：仅连接阶段失败兑底重试一次（`QqSender`）**：连接超时 / DNS / TLS 握手 / 连接被拒属「请求字节未到达平台」（必然未投递），重试不会产生重复通知；此类异常 JDK 不会自动重试（它只重试 `ConnectException` 的幂等请求），而线上裸奔易失败。请求阶段超时（已发出但无响应）结果未知，一律不重试（保持 D7），并以「结果未知，不重试」告警避免误判为确定失败
- **QQ 出站超时抬到连接 5s / 请求 10s（`QqApiClient`，原 3s/8s）**：给国内到 CDN 的链路抖动留余量
- **QQ 投递结果三态化（`QqSender.Outcome`：SENT / FAILED / UNKNOWN）+ 请求超时 10s → 30s**：2026-09 线上实测确认，主动消息（不带 msg_id）的平台响应可超 10s，**但消息实际已送达**——旧版把这类「响应迟到」统一报成 `发送失败` 并写入健康 `lastError`，既误判丢消息又刷屏。现：`UNKNOWN` 仅打一条 WARN（“平台可能已投递，未重试”）、不计入平台故障，`FAILED` 才告健康；请求超时给足 30s 以捕获慢响应（投递是异步 fire-and-forget，等待不影响服务器线程）
- **QQ 网关地址解析失败时复用最近成功地址（`QqGatewayClient`）**：`/gateway/bot` 限频（HTTP 400 code 100017）或网络抖动时，此前直接判「网关地址不可用 → 建连失败」并退避；现复用最近一次成功下发的 WS 地址建连（已下发地址长期有效，确失效时下一轮仍会重取），减少无谓断连

### ⚡ 性能（IM 线程卫生：服务器线程不再被 IM 网络等待阻塞）
- **网关首次建连异步化（`ReconnectingGateway.start()`）**：`resolveEndpoint()` 会做阻塞 HTTP（QQ/Discord `/gateway/bot`），而 `start()` 常由服务器线程调用（`/bot`、`/orzmc config reload` → 平台槽 reconcile）——此前主线程会等完整往返（最坏 5s+10s）。现首次建连交给网关自有调度线程，`start()` 立即返回（状态仍为 CONNECTING，重复 start 幂等）
- **`stop()` 不再阻塞调用线程**：`ReconnectingGateway.stop()` 去掉 `scheduler.awaitTermination(1s)`、Telegram `stop()` 去掉 `poller.awaitTermination(1s)`——`shutdownNow` + 状态自检已保证收敛，重载逐平台停旧建新时不再叠加主线程等待
- **token 刷新/角色判定不再占用 ForkJoinPool.commonPool + 不在调用线程等网络**：新增 IM 专用阻塞任务池（`ImWorkerPool`：具名 `orzmc-im-worker-*` 守护线程 ×4，插件卸载回收）。QQ/飞书发送路径的 `tokens.fresh()`（临期会同步换发 token，阻塞 HTTP ≤15s）与 TG/Discord/飞书角色判定的 `supplyAsync` 均改用该池——此前 `fresh()` 在调用线程（服务器线程）持锁等鉴权请求，角色判定则可能占满并行度仅为「核数-1」的公共池并饿死同池其他使用方
- **Telegram / Discord 出站与命令回复异步化（不再阻塞服务器线程）**：审查发现 QQ/飞书出站已是 future（fire-and-forget）、TG/DC 却是同步 `.join()`，而调用方就是服务器线程（通知、以及经 `runSync` 进命令层的回复）——单条消息最坏阻塞 10s（DC 私聊还要先建 DM 通道，串行两次）。现 `TelegramApiClient.sendMessageAsync`、`DiscordApiClient.sendChannelMessageAsync/ensureDmChannelAsync` 全链异步，`send/sendReply` 仅注册 `whenComplete` 回调回写健康；私聊走 `ensureDmChannelAsync().thenCompose(...)` 不阻塞。类注释同步修正（旧注声称“不触服务器线程红线”与实现不符）
- **发送成功即复位健康 `lastError`**（QQ/飞书/TG/Discord）：语义改为「当前错误」（此前为历史错误，恢复后仍长期显示旧错误）
- **入站消息 id 去重（防平台重放重复执行命令）**：QQ 断线走 `op6 RESUME` 会话续传、Discord Gateway 重连走 RESUME 补发遗漏事件——两侧均为「至少一次」投递，同一条用户消息可能被再次下发，而非幂等命令（`$e` 控制台执行 / `$b` 备份 / `$o` 优化 / `$r` 升降级）会被重复执行。现 QQ/Discord 入站处理器按消息 id 在 5 分钟窗口内只放行一次（新增 `InboundDedup`：原子判定、容量有界、无 id 时 fail-open 不吞消息）；TG 长轮询已按「严格推进 `offset=update_id+1`」防重拉，无需额外处理

## [1.0.26] - 2026-09-10

> 本版为**维护版本**：无生产代码变更——修复 tag 发布后的 version bump 自动化，并对齐贡献/发布文档。

### 🐛 修复（发布自动化）
- **tag 发布后 bump 步骤修复（#442/#444 + hotfix #445 落 main）**：1.0.25 正式发布实测——发布全绿但 `bump version` 失败（`error: The destination you provided is not a full refname`）。根因：tag 事件下 `actions/checkout` 为 detached HEAD，`git push origin "HEAD:$BRANCH"` 无法推断目标 ref（该 bump-via-PR 逻辑 #346 首次被 tag 实跑）。修复：refspec 全限定 `HEAD:refs/heads/$BRANCH` + 幂等（open PR 复用 / merged 跳过 / 残留分支 `--force`）；⚠️ 已 hotfix 到 main（tag 用 main 的 workflow）。详见 [发布手册 §5.5](docs/publishing-platforms.md#55-tag-发布后版本-bump-自动化含-2026-09-10-踩坑)

### 📖 文档（分支模型对齐）
- **`CONTRIBUTING.md` 按双轨三支模型重写**：旧版仍写「main 是唯一永久分支 / PR 目标仅限 main」，与新模型（默认分支 `develop`；feature/fix → develop；hotfix/里程碑 → main）矛盾，会误导外部贡献者；现补分支矩阵表、PR 流程（base=develop）、版本发布表（含 develop 行与 paths-ignore 说明）、分支命名对齐、AGENTS 单一事实源指引
- **README(en/zh)**：build / Publish 徽章显式 pin `?branch=main`（与 codecov `branch=main` 口径一致）；参与贡献行注明「日常 PR 打 `develop`，`main` 为发布线」；发布手册补 §5.5 踩坑记录（#446）

## [1.0.25] - 2026-09-10

> 本版主题：**多语言（中英双语）全量落地（i18n P0–P7）**，配套 QQ builtin 网关日志降噪、文档补齐与 CI 测试稳定性修复；默认语言仍为中文，老安装升级后体验不变。

### 🐛 修复（IM 网关日志降噪）
- **QQ builtin 网关 op7 例行轮换日志降噪（#433）**：QQ 服务端每 ~30min 下发 op7 轮换 → 主动断开+重连+resume 此前 5 条 INFO 刷屏；现「收到 op7 / 发送 resume / RESUMED / 主动断开（code=1000 非 remote）/ 建连成功」降为 FINE，意外断开、op9 无效会话、鉴权失败、建连失败仍保持 INFO。诊断时可调日志级别打开。

### 🐛 修复（CI 测试稳定性：WS 重连类偶发失败）
- **根因**：`TestWsServer` 在 TCP accept 后、WS 握手完成前就把连接放进 `connections()`，测试同步到 `connections().size()` 后立即 `sendText` 时，帧字节会先于 HTTP 101 到达客户端 → 客户端握手解析失败另起新连接，测试仍在旧连接等待 → 偶发超时（实证：#34192614457/#34470833633 `QqGatewayClientTest.op9_invalidSession_clearsAndFullyReidentifies`）。
- **修复**：`TestWsServer` 加握手闸门（`sendText/sendBinary/sendClose` 先等握手）+ 帧写入串行化；QQ op9 用例同步条件补客户端 onOpen；Discord `close4004` 改等 `listener.fatal` 回调（原先先轮询 `state` 再断言回调有竞态）；`OrzEasyBotTest` Mockito `timeout(1000)`→`5000`。
- **回归护栏**：新增 `TestWsServerTest`（半截握手请求 → `sendText` 阻塞 → 补全后 101 先于帧；去闸门则红）。

### 📖 文档（双通道选型对比）
- **新增 [`docs/manuals/channel-comparison.md`](docs/manuals/channel-comparison.md)**：EasyBot 网关 ↔ builtin 内置直连的全量差异对照、优缺点、**实例多开能力**（单实例多平台并行 / 同平台多 bot / 多台服务器共用机器人 / 双通道并行）与切换须知；`manuals/README`、`features.md §2`、`bot-easybot.md`、`docs/README` 同步索引

### ✨ 新功能 / 🛠 改进（多语言 i18n 一期，P0–P5 完成）
- **多语言基础设施** — `infra/i18n/`：内置 `messages/messages_zh-CN.yml` + `messages_en-US.yml`（zh 为主目录逐字基线），`config.yml i18n:` 段（default_lang/platform_langs），数据目录 `messages_custom_<lang>.yml` 覆盖层（即时 reload、空串屏蔽）；Lang 决议：游戏内跟随客户端 locale（`langFor(Player)`）、Bot 交互按平台、群事件通知默认语言 R1；`I18nCatalogConsistencyTest` + I18nHealth 一致性护栏
- **游戏内/Bot 全量文案迁语言包（P1–P3）** — common/teleport/whitelist/portal/tnt/player/geoip/login/guard/exploit/ratelimit/review/rank/prison/maintenance/guide/menu/bot/access_rule 等域分域迁移（中文零回归、英文随包交付；botcommands 11 命令与 `$cmd ?` 帮助双语）
- **事件通知正文迁语言包（P4a–P4d）** — 命令回复转 `{message}` 直通壳；事件正文（event.* 30+ 键，含维护事件/安全审计/审核/权限/坐牢）与维护场景/MOTD/阶段名（maintenance.motd.*/maintenance.stage.*）迁包；`templates.yml` 仅剩直通壳/格式表/配色/数据键；Templates 记录与 TemplatesBodyMigration 升级链（config-version 13→14）：存量盘「正文==旧默认」自动删键/翻壳回落语言包（备份 .bak，服主定制保留零回归）
- **P5 收尾** — 孤儿告警域键清理（login/guard/exploit/ratelimit alert_*）；server_load/server_stop 与 var 值词汇语言化（serverlife/audit/playermode）；Paginator 空列表正文参数化；/blacklist 游戏命令域去内联 zh（access_rule.* 18 键）；docs/features/README/CHANGELOG/交接同步

### ✨ 新功能 / 🛠 改进（i18n 二期 P6 补齐 + 发布链路修复，2026-09-08/09）
- **发布链路修复**：Hangar 上传 400 根因（changelog=%B 长 PR 正文被拒）→ 改 `--pretty=%s` 单行标题（#412）；里程碑 100 提交经 milestone-content 分支合入 main（#411，beta 1.0.25-dev.413）
- **$ 群帮助装配断点修复（#414）**：BotModule 未注入 I18nService → `$h`/`$cmd ?`/未知命令回落帮助恒 zh fallback → 注入 `platform.i18nService()`（帮助随 default_lang）
- **P6 游戏命令面（#415–#418）**：CommandFeedbackService 扩展（commandDescription/message/playerRequiredMessage/defaultMessage）；Review/Feature/Rank/Prison/Update/Blacklist Registrar 的命令描述（`cmd.desc.*`，进 `/help`）与运行时提示（player locale）；`/update` 状态 12 键（cmd.update_*）
- **P6 运维 /config 树（#419–#421）**：`/config` desc + `/config im` 子树（cmd.config_im_*）与 status/setup 面板行（cmd.config_im_panel_*/state.* 词表）；`OrzConfigCommand` 主树 31 键（cmd.config.*）
- **P6 review 类型语言化（#422–#423）**：review type 展示名 → `review.type.<id>` 词表（13 处 UI 消费）；摘要（summary）渲染层组装（summary_prefix/reason_sep 词表，zh 逐字不变）
- **i18n 边界文档化**：配置帮助说明（`ConfigPath.all()` description）与健康报告（validate issues）维持数据文档豁免（D 面，见 `docs/dev/i18n-plan.md` §8）；logger/异常/数据内容（templates/guidebook/config 值）豁免记录在案

### ✨ 新功能 / 🛠 改进（i18n 三审 P7，2026-09-09）
- **/bot 状态面板（#425）**：botstatus.* 词表（zh 自然化、en Enabled/HTTP ok，R1）
- **Paginator（#426）**：删 main 零调用的 zh 页脚 dead paginate（$w/$v 分页已走 bot.list.page_meta 键化）
- **$e 回显（#427）**：截断提示 {count} 模板参数化（bot.e.truncated）+ 执行状态 bot.e.exec_ok/exec_not_found
- **维护通知变量（#428）**：maintenance.mode.*/duration.* 词表（{label}/{duration_human} 不再 zh 硬注入；eventKey 判断改布尔）
- 三审复核豁免/撤销：en 值零中文残留；E（IM 停用告警）确认纯控制台日志撤销；D2（维护低频直行）可选遗留记录

### ⚠️ 升级注意
- **配置升级全自动，无需手动改文件**：本版 `config.yml` 新增 `i18n:` 段（`default_lang` 默认 `zh-CN` + `platform_langs` 按平台语言），启动时经 schema 自动升级补齐默认键；`templates.yml` 的 `config-version` 由 13 升到 14——存量盘中「正文==旧默认」的模板键自动删除并回落语言包，服主自定义过的正文一律保留（同目录 `*.bak` 备份，可审计）
- **语言包可覆盖**：数据目录 `messages_custom_<lang>.yml` 覆盖内置文案同 key（即时 reload 生效，空串 = 屏蔽该条），升级不覆盖存量定制
- **默认语言为 `zh-CN`**：不显式配置 `i18n.default_lang` 时行为与旧版一致（全中文）；游戏内反馈跟随玩家客户端 locale，Bot 交互按 `i18n.platform_langs`（未配则默认语言），群事件通知按默认语言渲染
- **配置帮助说明与健康报告**保持内置中文（数据文档豁免，详见 [`docs/dev/i18n-plan.md`](docs/dev/i18n-plan.md) §8 豁免表）

### 附注（owner 后续动作）
- en 校对（D7）见 `docs/dev/i18n-migration-handoff.md`；真机双语冒烟已用本机 runServer/runFolia 无头执行
  （Paper 存量盘 11→14 升级对照 42 项迁移 + zh/en 双语启动零告警 + Folia 全新安装零升级）
- P6/P7 真机视觉对照（`/help` desc、/apply /rank /update /config 树 /bot /$e 维护通知 zh↔en）待 owner 抽验（见 `docs/dev/i18n-gap-handoff.md` 收尾）

## [1.0.24] - 2026-09-06

### ✨ 新功能 / 🛠 改进（配置体系）
- **配置评审剩余项落地（2026-09-06）**：① C2 原子写——`ConfigManager.saveConfig` 改「tmp + 原子改名」落盘（运行时高频写文件 portals/access_rules/permission/im_bindings 防中断损坏）；② C1 im.yml 健康校验——`ConfigHealthCheck.validateIm`（backend 取值域 / builtin 平台段启用时凭据键存在性 / proxy host+port 类型），配置拼错从静默默认变显性告警；③ C4 config-schema-governance 增 §3.6 命名约定（snake_case 为准 / gamemode-correction 段与旧 record 命名例外登记）
- **config.yml 结构化重排（2026-09-06）**：段落按功能域聚类并加分区标题（一玩家名单 / 二 Bot 与命令 / 三移动与防爆 / 四安全与访问控制 / 五玩家权限与治理 / 六事件通知 / 七维护与生命周期），与 features.md 章节对应；纯文本重排（键路径集合校验一致、零语义变更、不抬 schema 版本）；文件头加组织导读注释
- **文档体系重构（2026-09-06）**：① 接入手册从 features.md §2 独立为 [`docs/manuals/`](docs/manuals/README.md)（公共骨架 bot-builtin-common + EasyBot 网关 + QQ/飞书/TG/DC 四平台册；各册只写平台差异，公共流程不重复）——features.md 1318→592 行回归「功能清单」定位，§2 为概览+手册索引；② features 补 TOC / §12 开发中徽记 / 状态头；③ 删除 sync-probe×2 探针残留；④ architecture/permission-groups/publishing-platforms/features 补状态头；⑤ docs/README 导航登记 manuals
- **Discord builtin 接入操作手册（真机验收版）**：`features.md` 新增 §2.9 Discord 平台接入手册（差异速览——开发者门户即时建 bot/MESSAGE CONTENT 特权 intent/会话粒度=频道/Gateway WS 出站免公网/代理出墙；阶段 A 平台侧——建应用+BOT、开 MESSAGE CONTENT INTENT、拉 bot 进服务器并建议 Administrator 角色；阶段 B 配置含全局 proxy；阶段 C 会话发现与绑定；阶段 D 验收清单；常见问题——@提及 snowflake 标记剥离/#4004 token 停用；出站域名 discord.com + gateway.discord.gg；能力边界）；§2.1 改述「QQ/飞书/Telegram/Discord 已落地」
- **Telegram builtin 接入操作手册（真机验收版）**：`features.md` 新增 §2.8 Telegram 平台接入手册（差异速览——BotFather 即时创建/长轮询免公网入站/chat_id 负整数群语义/代理出墙 D13；阶段 A 平台侧——BotFather 建 bot+关 Privacy mode 收群普通消息；阶段 B 配置含全局 proxy 段；阶段 C 会话发现与绑定；阶段 D 验收清单；常见问题——@提及剥离/主动私聊限制/代理；出站域名 api.telegram.org；能力边界）；§2.1 改述「QQ/飞书/Telegram 已落地」；§2.6 跳转指引补 §2.8
- **飞书 builtin 接入操作手册（真机验收版）**：`features.md` 新增 §2.7 飞书平台接入手册（差异速览/阶段 A 平台侧——企业自建应用+权限+长连接事件订阅/阶段 B 配置/阶段 C 会话发现与绑定/阶段 D 验收清单/常见问题/出站域名 R11/能力边界）；§2.1 改述双通道「QQ/飞书已落地」；§2.6 加跳转指引并同步 B4 期望日志为多平台通用文案（顺带 Provider 启用日志改为列出实际可用平台 qq/feishu）
- **发布流程验证（2026-09-04）**：里程碑 PR（develop→main）原生 auto-merge 探针（纯文档，不发版）
- **发布治理调整（2026-09-04）**：`publish.yml` 对纯文档/CI/流程改动（`docs/**`、`*.md`、`.github/**` 等）跳过发布；分支模型引入 `develop` 集成分支——日常 PR 合 develop（CI 照跑不发布），main 仅 owner 验收的里程碑与批准热修复（并 main = 一次 beta）；AGENTS.md 版本规则与开发流程同步（beta 应对应已验收功能集，不再为逐中间提交/纯文档发版）
- **QQ builtin 接入操作手册定稿（真机验收版）**：`features.md` §2.6 重构为分阶段跟随式手册（0 概念速览 / 阶段 A 平台侧 / B 插件配置 / C 会话发现与绑定 / D 验收清单），每阶段附期望日志与完成标志；补 QQ 平台两项必需消息权限（群内全部消息、主动发言）与真机踩坑排查表；明确「改 im.yml 需重启、bind 即时生效」的生效边界
- **IM 双通道用户指南**：`features.md` 新增 §2.6 builtin 内置直连配置指南（backend 切换/im.yml 凭据/`/config im` 命令/QQ 会话值/出站域名放行清单 R11/能力边界），§2.1 与 §2.5 改述双通道语义（文档纪律：行为/配置变更与代码同批）
- **文档结构重组**：新增 [docs/README.md](docs/README.md) 文档导航（按读者角色 + 时效组织）；历史快照/验收/已完结路线图统一归档 `docs/reports/`（9 份，逐份加「状态：归档」头）；`code-quality-roadmap.md` 移入 `docs/roadmap/`；`commercialization.md`（商业策略）移出工作树（PUBLIC 仓库不放经营内容，可经 git 历史恢复）
- **内容治理**：`features.md` 补齐 §5.5 危险命令拦截 / §5.6 聊天反垃圾 / §5.7 进服限流 / §5.8 漏洞加固 / §15.7 坐牢治理（prison）章节，修正 GeoIP 失败策略表述（默认 fail-close）；`quality-testing-plan.md` 功能清单去重收敛至 features.md、e2e 用例清单与实现对齐；文档与代码数量漂移修正（配置记录类 20/15→23）

### ✨ 新功能
- **IM 双通道 + 内置直连（builtin）QQ adapter** — 在默认 EasyBot 网关通道之外提供插件内置直连（方案 docs/dev/im-gateway-inhouse.md）：
  - `im.yml` 的 `backend: easybot|builtin` 全局切换（默认 easybot 零风险兜底；改后 `/config reload im` 或重启生效）；**无可用平台时停用群功能并告警，不自动回退**（D3）
  - builtin QQ：出站 WS 网关（identify/resume/心跳/断线指数退避重连）+ 下行 REST（群/私聊，被动回复带 msg_id）+ 入站事件归一与角色判定（群主/管理员），业务层命令/通知语义与 EasyBot 通道一致；凭据经 `im.yml platforms.qq`（app_id/client_secret）换取 2h access_token 自动预刷新
  - 会话绑定 `im_bindings.yml` + `/config im setup|status|bind|test` 管理命令（D10 仅控制台/游戏内 op）：bind 持久化即时生效；未绑定会话来消息只进控制台日志与 status 候选（D11），绑定后候选自动清除
  - 能力边界：仅文本（D6）、发送尽力一次不重试（D7）、单凭据单实例（R3）；出站域名放行清单见 features.md §2.6（R11）
- **插件自更新（基于 Hangar）** — 不再需要手动下载 jar 再丢进 `plugins/update/`：
  - `update.channel`（默认 `release` 正式版；`beta` 为 `-dev` 开发版）选择更新通道，启动后按 `update.check_interval_hours`（默认 12h）异步检查新版本，不卡主线程
  - 发现新版本时默认仅控制台提示，管理员 `/update check` 查询、`/update now` 手动下载；`update.auto_download: true` 后自动下载
  - 下载走 CDN 直链 + **sha256 校验**，通过后按平台原始文件名（如 `OrzMC-1.0.24.jar`）原子落盘 `plugins/update/`（含 `.part` 临时文件清理与旧名暂存清理，防下载损坏/多版本并存），重启服务器即由 Paper 自动完成替换
  - 版本判定精确：构建期烘焙发布串 + HEAD 提交时间，杜绝 `-dev.N` 构建与基础版本误判；远程发布时间早于本地构建（本地更新尚未发版）或已暂存待重启的版本不重复下载；并发下载单飞防重
  - Folia 安全：调度链走 global region，全部网络/文件 IO 走异步线程；`update.enabled: false` 后停止周期检查（`/update` 手动命令仍可用）
  - 既有安装经 schema 自动升级（config-version 11）注入 `update:` 段，无需手动补配置

- **配置文件 schema 自动升级（框架落地）** — 结束「升级需手动删除全部配置再重生成迁移」的历史操作：
  - `config.yml` / `templates.yml` / `easybot.yml` 顶层新增 `config-version` 版本标记，插件启动时对比磁盘与内置版本
  - 磁盘版本低于内置（含无标记旧装、`#238` 前的旧 `config-version: 2`）→ 自动执行：备份原文件为 `*.bak` → 深合并补齐缺失默认键/段（已有值一律不覆盖）→ 写回新版本标记并打印升级报告
  - 版本一致时零打扰（不写文件、不告警）；磁盘版本更高（插件降级）或文件疑似 YAML 损坏时跳过并告警，避免误覆盖
  - 运行时数据文件（`portals.yml` / `access_rules.yml` / `permission.yml` / `guide_book.yml`）明确不纳入 schema 迁移
- **旧版默认值自动翻转（仅针对仍用旧默认的安装）** — legacy 升级时若磁盘值恰为旧版默认（`rank_colors.tab_enabled: true`、`chat.max_messages_per_minute: 6`、`login_rate_limit.max_login_attempts_per_minute: 5`、`login_rate_limit.max_concurrent_per_ip: 3`、`player_notify.window_ms: 3000`、旧 4 项 `entity_teleport_whitelist`）自动推进到新默认；已手动自定义过的值一律保留并日志列出「保留自定义」，不再需要对照 `#238` 前旧默认逐项手动改
- **模板健康检查全量解锁** — `templates.yml` 历史上因「升级安装不补新默认」排除在校验外的 9 个事件 key（`command_guard_blocked` / `security_audit` / `login_rate_limit_alert` / `exploit_blocked` / `ip_blacklist_block` / `player_name_block` / `prison_imprisoned` / `prison_released` / `player_digest`）收回 `TemplateKeys.ALL` 统一校验；schema 自动升级会为旧装补齐缺失模板，彻底消除升级后每次启动的持久「缺失」告警，内置 `templates.yml` 必须覆盖全部 key（单测钉死）

- **访问规则统一（IP 黑名单 + 玩家名规则）** — 新增 `AccessRuleService` 统一管理登录访问规则：
  - IP 黑名单继续支持精确 IP / CIDR / 通配符
  - 玩家名新增 `exact / prefix / suffix / contains / glob / regex` 六种匹配方式，默认大小写不敏感
  - prelogin 顺序固定为维护模式 → IP 黑名单 → 玩家名规则 → GeoIP
  - `$d` 与 `/blacklist` 保持旧 IP 语法兼容，并新增 `player <type> <value>` 子命令管理玩家名规则
  - 运行时规则持久化到 `access_rules.yml`（取代旧 `ip_blacklist.yml`）

### ⚙️ 配置默认值调整
- `rank_colors.tab_enabled` 默认改为 `false`（Tab 不再默认按权限着色）
- `login_rate_limit.max_login_attempts_per_minute` 默认改为 `20`，`max_concurrent_per_ip` 默认改为 `5`
- `chat.max_messages_per_minute` 默认改为 `20`
- `player_notify.window_ms` 默认改为 `1000`
- `guard.audit_enabled=true` 时，危险命令 WARN 不再重复刷控制台，细节由 `audit/command_audit.log` 承载
- `geoip.fail_open` 新增（默认 `false` = fail-close）：GeoIP 查询失败（上游异常/超时/空国家码）时默认拒绝进入，需放行时手动设 `true`（fail-open）

### 🐛 修复
- **访问规则并发与线程安全（审查发现 P1-1/P2-1）**：
  - `AccessRuleService.reload()` 加 synchronized，与 add/remove 互斥，避免「重载读旧快照」在变更间隙覆盖刚提交的内存规则
  - 落盘改经 `ConfigManager.updateConfig` 原子完成 set→save，与 `reloadConfig` 互斥，消除「get/set 间隙实例被替换导致写丢失」
  - `$d` 访问规则命令统一调度到全局线程执行：persist 的同步磁盘 I/O 不再阻塞 WS reader 线程，`$d` 间按到达顺序 FIFO 串行（添加后立刻 list 读最新）
- **`/blacklist` 玩家名规则不被 IP 简写吞掉（审查发现 P1-2）**：`/blacklist player <type> <value>` / `-player` 不再误入 IP 添加/移除分支；`/blacklist player` 单独列出玩家名规则（对齐 `$d player` 语义）
- **名称未上报时跳过玩家名规则匹配（审查发现 P2-2）**：离线模式 profile 未上报名称时不再用「未知玩家」占位符参与匹配，避免命中过宽规则（如 `contains:a`）误封合法玩家；通知与 GeoIP 仍用占位名展示
- **玩家名规则解析抽公共入口（审查发现 P3-1）**：`PlayerNameRule.parse` 统一解析/校验（类型 + 正则合法性），bot `$d` 与游戏内 `/blacklist` 共用，消除两处重复
- **玩家名关键字大小写不敏感（审查发现 P2）**：`$d Player exact foo` 之前会被当成 IP 规则静默误加并回复「已添加」造成错误安全感；现 `player` / `-player` / `player list` 关键字大小写不敏感，`$d PlayerX` 等畸形输入落入用法错误而非 IP 分支
- **`$d` 访问规则命令异常兜底（审查发现 P3-1）**：`runSync` 派发后异常不再被 InboundEventParser 捕获，现包一层 `handleBlacklistSafely` 恢复服务端日志 + 群内错误反馈
- **落盘失败显式告警（审查发现 P3-3）**：`AccessRuleService.persist` 消费 `updateConfig` 返回结果，写入失败（配置未注册等）时 `logger.warning` 显式告警，避免规则静默仅存内存、reload 后消失
- **空串玩家名同样跳过名称规则匹配（审查发现 P3-4）**：profile 上报空串（离线模式变体）与 null 等价处理，均不参与玩家名规则匹配
- **`/blacklist` 玩家名规则首词误当 IP（审查发现 P2）**：`/blacklist add|remove <pattern>` 与 `/blacklist -<pattern>` 简写在落入 IP 分支前增加玩家名语法守卫——`player` 前缀或首词为六种匹配类型之一（如 `prefix bot_`）时提示玩家名规则用法，不再静默把该串当 IP 添加/移除并回假成功；`$d` 简写同步收紧
- **移除假成功改真实反馈（审查发现 P3）**：`AccessRuleService.removeIpPattern` / `removePlayerNameRule` 返回是否确有移除；`$d -<IP>`、`/blacklist remove <IP>` 与玩家名规则移除对不存在目标回「未找到」而非无条件「已移除」；游戏侧玩家名规则值空串时提示用法而非假成功
- **`rank_colors` 配置健康检查（审查发现 P3）**：新增 `rank_colors` 段校验（enabled/nametag_enabled/tab_enabled 布尔类型 + op_color/colors.* 合法命名色或 `#RRGGBB`），非法配置在 `/orzmc config validate` 显式提示
- **`command_policies` 改动即时生效（审查发现 P3，pre-existing）**：命令拦截器改为惰性读取 `command_policies`，`/orzmc config set command_policies.*` 后冷却与 admin-only 立即生效，无需重启或 reload（此前在 `minecraft:reload` 前仍沿用旧值）
- **`$d -` / `/blacklist -` 简写 trim 收紧（审查发现 P3）**：`-` 简写去破折号后 `trim()`——`$d -` / `/blacklist -`（空模式）回用法提示；`$d - exact foo`（破折号后带空格）不再因首词空串绕过玩家名规则守卫，`$d - 1.2.3.4` 空格变体现在也能正常移除 IP
- **玩家名规则增删反馈抽公共构建器（审查发现 P3）**：新增 `PlayerNameRuleFeedback.feedback`（解析 + 合法/非法 + 增删与已移除/未找到反馈）供 bot `$d` 与游戏内 `/blacklist` 共用，消除两处实现漂移并为游戏侧反馈逻辑补上单元测试
- **玩家名规则「未找到」改用 error 模板键（审查发现 P3）**：bot 侧移除不存在的玩家名规则由 `command_blacklist_remove` 键改用 `command_blacklist_error` 键，与 IP「未找到」一致（模板均纯文本渲染 message，无展示差异）
- **Bot 命令帮助补全使用示例**：`$d ?` 补齐玩家名规则 6 种匹配类型（`exact`/`prefix`/`suffix`/`contains`/`glob`/`regex`）清单与全类型示例；`$v ?` 补充 `yes`/`no` 别名与同玩家多类型申请用 `$v y <typeId> <玩家>`；`$p ?` 补充 `up`/`down` 别名。仓库文档（`docs/features.md` / `docs/architecture.md`）同步 `$d` 示例

### ⚠️ 升级注意
- **配置升级已自动化，无需再手动删档重生成**：升级后启动即自动完成备份 → 补缺 → 旧默认翻转 → 版本回写（见「✨ 新功能」schema 条目）。`config.yml` / `templates.yml` / `easybot.yml` 的 `config-version` 由插件维护，**不要手动改/删**；若需审计变更，比对同目录 `.bak` 文件即可
- **GeoIP 失败策略默认改为 fail-close**：此前 GeoIP 查询失败一律放行（fail-open），现默认拒绝进入（安全优先）；依赖旧行为的服务器请在 config.yml `geoip:` 段显式设 `fail_open: true`
- **旧 `ip_blacklist.yml` 不再读取**：本版本起 IP 黑名单与玩家名规则统一存于 `access_rules.yml`，存量封禁数据不自动导入，升级前请将旧规则手动迁移到 `access_rules.yml`
- **旧独立配置文件不再读取**：配置统一从 `config.yml`（已含 `command_policies` / `rank_colors` 等全部分段）与 `templates.yml` 读取，不再自动 fallback 到旧 `maintenance.yml` / `whitelist.yml` / `tnt.yml` / `player_notify.yml` / `ip_whitelist.yml` / `guard.yml` / `chat.yml` / `login_rate_limit.yml` / `exploit_hardening.yml` / `rank_colors.yml` / `styles.yml` / `commands.yml`。这些旧文件中的自定义值请迁移到 `config.yml` 对应分段；`config-version` 过旧提醒已随旧文件读取一并移除

### 📦 依赖与测试
- Paper API 升级到最新稳定版 `26.2.build.119-stable`，MockBukkit 同步升级到 `mockbukkit-v26.2:4.116.1`
- `ServerMock.getWorldContainer()` 仍未实现（官方 PR #1618 跟踪中），插件启动清理改为获取失败时跳过并告警，避免集成测试被静默 SKIPPED
- E2E Mineflayer 固定 `4.37.1` + `minecraft-data@3.113.2`，连接协议固定 `1.21.11`（Paper 26.2 兼容）

## [1.0.23] - 2026-08-21

### ✨ 新功能
- **Tab 着色独立开关 `rank_colors.tab_enabled`（#221）** — 与 `nametag_enabled` 对等，单独控制 Tab 列表是否权限着色：
  - `tab_enabled: true`（默认）：Tab 名按等级/OP 着色，与头顶/聊天三处统一
  - `tab_enabled: false`：Tab 名 `playerListName` 置空，恢复服务器原计分板队伍/vanilla 渲染（**team 前缀 + 真实名**），仅头顶+聊天着色
  - **总开关 `enabled: false` 同样置空**：三处着色全停，Tab 一并恢复服务器原显示策略
  - `/orzmc config set/reset rank_colors.*` 改动后经调度线程立即对所有在线玩家热生效（消除原最长 ~60s 周期自愈延迟）
  - 旧服升级自动回填 `rank_colors.tab_enabled` 键（`/orzmc config get` 不再显示 `<null>`）

### ⚠️ 升级注意
- `rank_colors.tab_enabled` 默认 `true`（行为与 1.0.22 一致，Tab 继续着色）。若希望 Tab 恢复服务器原 team 前缀显示，设 `rank_colors.tab_enabled: false`。
- **已知固有交互**：`tab_enabled: false` 且 `nametag_enabled: true` 时，玩家仍处于 orzmc 计分板队伍（头顶着色所需），Tab 回退渲染会沿用该队伍 rank 色——计分板 team 机制决定，无法避免；三处全关或仅聊天着色请设 `nametag_enabled: false` 一并恢复。
- **昵称取舍**：置空后 Tab 显示真实名 + 原 team 前缀，EssentialsX `/nick` 昵称不再体现在 Tab（头顶名牌/聊天仍保留昵称）。

---

## [1.0.22] - 2026-08-21

### ✨ 新功能
- **权限等级玩家名颜色（#219）** — 按 LuckPerms track 四级权限（default→member→builder→admin）在头顶名牌/聊天/Tab 三处统一按等级着色，纯颜色不加前缀，玩家可一眼识别他人权限等级：
  - 头顶名牌：计分板 `orzmc-<组>` 队伍色（16 命名色，`#RRGGBB` 自动吸附最近命名色）；聊天：`AsyncChatEvent` LOWEST 设渲染器；Tab：`playerListName` 用 displayName 纯文本（保留 EssentialsX `/nick` 昵称）
  - **OP 独立体系优先**：`isOp()` 显示 `op_color`（默认金）归 `orzmc-op` 专属队伍，与等级组无关，防同组非 OP 串色
  - **冲突感知**：只管理 `orzmc-*` 队伍；外部插件已占用玩家名牌队伍即让位（聊天+Tab 照常），绝不碰任何队伍 prefix/suffix
  - **EssentialsX 兼容**：聊天/Tab 保留 `/nick` 昵称；聊天渲染器 LOWEST 设置 → EssentialsChat 等格式化插件更高优先级覆盖即让位，rank 色保留在 Tab+头顶
  - **实时刷新**：LuckPerms UserTrackEvent → 等级变更即时变色；60s 周期自愈兜底（覆盖手动 `lp user X parent set` 等不触发事件的操作）
  - **Folia 线程安全**：计分板/Tab 全部经 global 调度器；聊天异步线程只读 LP 在线缓存零阻塞；LP 缺失时全员 default 灰
  - 配置新增 `rank_colors` 段（幂等迁移，`/config reload` 热生效 + `/orzmc config set rank_colors.*` 热调）

### ⚠️ 升级注意
- `rank_colors` 默认启用：升级后首次启动自动写入默认段（不改已有配置），装上即按等级着色；不想启用请设 `rank_colors.enabled: false`。无 LuckPerms 的服务器全员显示 default 灰（OrzMC rank 体系本就依赖 LP）

---

## [1.0.21] - 2026-08-21

### 🐛 修复
- **实体传送策略默认收紧 + 下界传送门放行（#218）** — `entity_teleport_enabled` 默认由 `true` 反转为 `false`（防 `@e` 选择器误用把海量实体传送到虚空/岩浆造成地图灾难）；白名单扩充覆盖常见被动/友好实体（村民/牲畜/友好水生/傀儡，TAMEABLE 按接口判定覆盖猫狗鹦鹉+全部马科）；下界传送门穿越（EntityPortalEvent）**始终放行**，不受开关影响（掉落物/矿车/船/生物照常过门），策略只作用于命令/插件触发的传送

### ⚠️ 升级注意
- ⚠️ **`entity_teleport_enabled` 新默认值只对新装服生效**：存量 config.yml 已写入旧值 `true` 会保留（代码不覆盖已有配置）。如需收紧请在 config.yml 手动改为 `false`，**并补全白名单**（存量白名单仅 4 项，需手动追加 VILLAGER/COW/PIG 等新默认项，否则这些实体命令传送会被拦截）

---

## [1.0.20] - 2026-08-20

### 🐛 修复
- **备份/优化 input 改回世界根目录（#217）** — 26.1+ 布局下 `World#getWorldFolder()`/`getWorldPath()` 返回的是维度数据目录（`world/dimensions/minecraft/overworld`）而非世界根，直接用作 input 会漏备 level.dat/players/世界级 data/下界/末地（#215 回归）——改回 `getWorldContainer()` + server.properties `level-name` 定位世界根；backup/ 与它兄弟路径，天然满足 backup-core 0.3.x 的 input/output 不重叠校验

---

## [1.0.19] - 2026-08-20

### 🐛 修复
- **BUG-E2E-004：symlink 世界备份空跑假完成（backup-core，OrzMCBackup #50/#51）** — Folia 等以符号链接挂载世界目录的场景下，`RealFileSystem.walk` 不跟随符号链接，`$b` 备份静默产出 22B 空 zip（无任何报错）——backup-core 修复（walk 跟随符号链接），双核心复验 246,963/246,963 区块全量备份 ✅
- **备份失败静默化（0.3.x 适配）** — 备份完成但 zip 未落盘时明确报「地图备份失败」并跳过旧备份清理（防 prune 误删唯一可靠副本）；zip 落盘判定用 mtime（同名覆盖不误判）

### ✨ 新功能
- **备份目录迁移到服务器核心根目录** — `plugins/OrzMC/backup/` → `<worldContainer>/backup/`（快照/迁移整体打包）
- **备份中间目录统一在 `backup/` 内处理** — backup-core 临时目录 = `backup/tempDir/`（Cleanup 阶段自动删除），zip 直接落 `backup/`；不再依赖系统临时目录
- **启动清理** — 崩溃/断电残留的 `backup/tempDir` 启动时异步清理（MaintenanceModule.setup）
- **备份/优化 input 改为世界目录** — `getWorldFolder()`（尊重 level-name，优先含 dimensions/region 的真实世界目录）——backup-core 0.3.x overlap 校验天然满足，避免误选非主世界漏备

### 📦 依赖
- backup-core 0.2.2 → **0.3.1**（symlink walk 修复 + 0.3.x API：IOOptions 三参 syncOnFinalize）

### ⚠️ 升级注意
- 备份目录位置变化：存量 zip 位于 `plugins/OrzMC/backup/` 的服务器，升级后请手动迁移到 `<worldContainer>/backup/`（或从新备份开始）
- 备份为「优化式备份」（InhabitedTime 阈值 `maintenance.optimize_tick_time_threshold` 默认 300 秒过滤低活跃区块），如需逐字节全量请用外部快照/全量备份工具

---

## [1.0.18] - 2026-08-19

### 🐛 修复
- **BUG-001：`$w` 白名单分页 Folia 异常（#198）** — Folia 下分页命令抛异常（第一页即炸）——分页偏移钳位修复 + 回归护栏；Paper/Folia 双核心验证
- **BUG-002：地图备份三层根因（backup-core v0.2.1/v0.2.2，OrzMCBackup #46/#47）** —
  - 压缩字节垃圾值（~56 处损坏 chunk）→ UNKNOWN 枚举透传，损坏区块安全保留（不再中断备份）
  - 长度字段荒谬值（如 0x789cd12e≈20 亿）→ >8MB 双守卫短路
  - **EOF 死循环**：损坏 chunk offset 越过文件末尾 → `BufferedRafAccess.readFully` avail=0 时 remaining 不减 → CPU 100% 卡 49% → EOF 保护抛异常快速跳过
  - 插件侧 errorHandler 聚合扩展（覆盖 Write 类损坏 chunk 错误），Done 时统一汇总「含 N 个损坏区块已安全保留」，不再误报失败
- **BUG-003：CommandGuard 审计日志刷屏（#198）** — 命令方块循环注入（20 条/tick）曾产生 21 万条 WARN/53MB/20 分钟——「危险命令放行」WARN 日志 5s 限频（其余降 fine，审计记录不受影响）+ BLOCK 管理员通知 10s 限频（复用 ThrottledNotifier）；实测 4 分钟 13 条（修复前 4800+，~370 倍降幅）

### 🚀 性能
- **备份并行化（#198）** — `RuntimeOptions(0)`（单线程）→ CPU 逻辑核数并行（backup-core 按维度+区域并行）——317 万 chunk 世界备份 14分21秒 → **5分59秒**（2.4 倍提速，扫描速率 5 倍）

### ✨ 新功能
- **群消息统一日志（#201）** — Notifier.routeEvent 统一记录渲染后的群消息（`[群消息:<key>]` 前缀 + ⏎ 换行转义），所有通知类型（白名单拦截/IP黑名单/上下线/审核/异常）进服务器日志——E2E 断言 + 排查投递问题的一手证据，不再依赖 EasyBot API
- **E2E 自动化测试套件（#198-#202）** — 插件仓库 `e2e/`：6 个用例（Bot 命令 / 玩家命令 / 安全拦截 / 世界维护 / 群消息发送 / 权限审核消息）双核心（Paper + Folia）全量回归，Folia 32/32 + Paper 32/32 + 群消息 11/11×2 + 权限 19/19×2 全绿
  - run-all.sh 双核心适配：日志路径 / RCON 端口按端口自动推断（25565→Folia，25566→Paper）
  - **前置模板一致性检查（#200）** — templates.yml 与仓库 diff 拦截（防配置漂移导致群消息格式回归，如 `{online_list}` 字面量残留）
  - 占位符残留检查：所有群消息断言含「无 {xxx} 字面量」校验

### 📦 依赖
- backup-core 0.1.6 → **0.2.2**（#198）

### ⚠️ 升级注意
- 群消息通知样式（#197 表情标题+分割线版块式）已并入本版：存量服升级后需同步新 `templates.yml` 并 `/config reload`，否则仍显示旧样式（详见 #197 说明）
- `entity_teleport_enabled` 语义反转修正（2026-08-16 记录，随本版正式发布）：配置名与实际行为原先相反（设为 `true` 反而限制传送）。现修正为：`true`（默认）= 允许所有实体正常传送（兼容原版行为），`false` = 仅白名单内实体可传送。⚠️ 现存 config.yml 中的 `entity_teleport_enabled: false`（旧默认值）在新语义下将变为「仅白名单可传送」，未自定义过该键的服务器请手动改为 `true`

---

### 🎨 样式（并入本版）
- **群消息样式统一（#197）** — 四类群通知改为「表情标题 + 分割线 + 内容」版块式排版：
  - 白名单拦截：`🙅🏻‍♂️ {玩家} 尝试加入服务器，被白名单拦截`
  - 上下线/被踢：`🎮 当前玩家(N/上限)` 头部 + `🥰 上线` / `😋 下线` / `😂 被踢` 三版块；空版块连同分割线整体省略，版块内 1 人不显示人数、多人显示 `(N)`；单发与聚合摘要共用同一样式
  - 审核消息：`🙋🏻‍♂️ [申请发起]` / `↩️ [申请撤回]` / `❌ [申请拒绝]` / `✅ [申请通过]` 标题行 + 摘要正文（通过/拒绝附 `审核人：` 行）
  - 异常消息：`⚠️ 服务器异常` 外壳 + 异常项列表（支持多项同时显示；白名单关闭告警同款式）
  - 分割线统一为 33 个 `-`；`exception_alert` 消息格式由 CODE_BLOCK 改为 PLAIN（不再套代码块围栏）
  - ⚠️ **升级注意**：本次为**修改既有模板键的值**（非新增键），存量服的 `templates.yml` 不会自动更新——
    升级 jar 后需将新 `templates.yml` 同步到各端并 `/config reload`，否则仍显示旧样式；
    同时移除已失效的 `player_notify.include_online_list` 配置项（新样式头部 `🎮 当前玩家(N/上限)` 已含人数，摘要不再附带在线列表）

### 🚀 平台兼容（并入本版）
- **Folia 全面适配（#186-#190、本 PR）** — 插件现同时支持 Paper 与 Folia 双运行时：
  - `paper-plugin.yml` 声明 `folia-supported: true`，同一 shadowJar 双端兼容
  - 调度统一切到 Folia 兼容调度器（global region / async），实体、方块、区块操作按 region 线程亲和迁移，TNT/通知聚合等共享状态并发安全化
  - 本地 `./gradlew runFolia` 起真实 Folia 调试服务器；`./gradlew foliaSmoke` 无头冒烟（启动 → 插件加载 → 干净退出）
  - Modrinth 单独声明 `folia` loader（Hangar 无 FOLIA 平台，兼容性由 PAPER 条目承载）
  - CI 新增 `folia-smoke` job 每次 PR 真实启动 Folia 回归（初期 `continue-on-error: true`）
  - 详细评估与测试策略见 [docs/folia-migration.md](docs/folia-migration.md)


## [1.0.17] - 2026-08-13

### ✨ 新功能
- **`$e` 命令输出完整捕获（#172）** — 后台指令执行结果不再只是「命令已执行/执行失败」状态文本：
  - 同步代理捕获 + Log4J 日志窗口兜底（40 tick ≈ 2s 收集窗口），异步输出（Essentials `/list`、LuckPerms 查询等）也能完整回传群聊
  - 命令回显（`issued server command`）与玩家聊天行噪音过滤；同步/日志行保序合并去重；超 30 行截断防刷屏；日志缓冲溢出时输出头部提示「可能不完整」
- **备份/优化完成消息耗时中文可读化（#171）** — 新增 `{duration_human}` 模板变量：`854毫秒` / `35秒` / `2分35秒` / `1小时2分3秒`（保留 `duration_ms` 兼容旧模板）
- **群指令帮助信息统一改版** — `$h` 采用 🤖 标题 + 👨💼/👨🏻💻 分组 + ASCII 虚线分隔；`$cmd ?` 采用 🎯📚🚀 三段式用法模板；必选参数 `<xxx>` / 可选参数 `[xxx]` 语义区分

### 🐛 修复
- **`$b`/`$o` 等重量级命令误触（M1-M4 审查修复）** — `$cmd ?` 拦截放宽为前缀匹配（`$b ?x` / `$b ? 2` / 全角空格 `$b　?` 均视为帮助请求），`$e` 特判精确匹配（控制台命令可能以 `?` 开头）；U+3000 全角空格归一化防绕过
- **`$p`/`$v` 无参数回退统一** — fallback 文本与 `$x ?` usageTip 完全一致；`$d`/`$v`/`$p` 用法行对齐修复

### ✅ 测试
- 新增 LogCaptureService（多线程/容量驱逐/ANSI 剥离/缺口检测）、OrzLog4JCaptureAppender（真实 Log4J 链路）、CommandOutputAssembler（噪音/去重/截断）、`$e` 窗口流程（水位先于执行、回退、溢出提示）等测试
- 累计 973 个测试用例（`@Test`）

### 📝 文档
- 权限文档收敛校正——版本号更新、复验标注、历史快照指针（#170）
- builder 组补充 Litematica 投影权限并修正节点计数（#169）
- README / README.zh-CN 同步最新功能

### ⚙️ CI/CD
- 依赖升级：gradle-wrapper 9.6.1 → 9.7.0（#167）、setup-java 5.6.0 → 5.7.0（#168）、gradle/actions 6.2.0 → 6.3.0（#166）

---

## [1.0.16] - 2026-08-09

### ✨ 新功能
- **权限晋升系统二期（Rank & Review 通用审核框架）** — 一期自动晋升 + 二期申请审核全链路：
  - 通用审核框架：注册式审核类型（`builder-promotion` / `admin-promotion`），申请 → 审核 → 处理 → 通知全流程编排，新增审核类型零框架改动
  - 单一权限配置文件 `permission.yml`（两段式：`config` 阈值节 + `reviews` 申请记录节），权限组状态由 LuckPerms track 持有，本地不存储
  - 游戏内命令：`/apply`（提交/查询/撤回）、`/review approve|reject <玩家>`（审核）、`/rank [玩家]`（查询权限组/进度/下一步可申请）
  - 群指令：`$v l` 待审列表 / `$v y|n <玩家>` 审核、`$p u|d <玩家>` 手动升降级（`default→member→builder→admin` 四级，track 钳位）
  - `member→builder` 与 `builder→admin` 均走 `/apply` 申请审核；`default→member` 在线时长达阈值（默认 10 小时）自动晋升
  - 在线列表与上下线广播显示权限组（`玩家名(op) 游戏模式 权限组`），权限组中文名由 `RankService.groupDisplayName` 单一事实源提供
- **TNT/爆炸告警突发聚合** — 大面积爆炸或发射器快速射 TNT 不再刷屏：
  - 同一区域（128×128×64 方块）+ 同类型事件在聚合窗口内合并，窗口尾部只发一条告警（带 `×N` 次数与首个事件坐标）；批次内事件不立即发送，避免「立即发送 + 尾部汇总」双条刷屏
  - 方块爆炸统一归并为 `方块爆炸` 标签，不再按方块材质拆分
  - 新增配置 `tnt.notify_aggregate_ms`（默认 3000ms）控制聚合窗口，既是突发合并也限制持续刷屏频率
  - 仅影响 TNT/爆炸相关告警，玩家上下线等其它消息不受影响
- **实体传送可配置化** — 默认不禁止实体传送（兼容原版行为，如村民/动物过下界传送门）；开启后仅白名单实体豁免（默认 `TAMEABLE` / `ENDERMAN` / `ARMOR_STAND` / `SHULKER`，支持任意大写 `EntityType` 名）
- **GeoIP 上游异常私信告警管理员** — 上游查询失败/超时/返回空国家码时 fail-open 放行，并私信告警管理员（1 分钟限频，日志始终保留完整现场），告警不入玩家群

### 🐛 修复
- **GeoIP 频繁 fail-open** — 统一登录阻塞决策超时预算（3 秒），与上游查询超时对齐，避免预算不一致导致误放行
- **传送弓远射不传送** — 沿箭的飞行路径 force-load 区块（提前约 24 格异步加载，路径不留缺口），修复箭进入未加载区块冻结导致 `ProjectileHitEvent` 不触发、传送落点错误
- **LuckPerms 已有组校正（#163）** — 启动时校正已有权限组的继承链与 track 链序（只动继承，不碰任何权限节点；组内权限完全以线上定义为准）
- **TNT 聚合健壮性** — 窗口尾部调度成功后才入表，避免中途异常留下孤儿条目导致该区域 key 永久静默且 map 无界增长
- **聚合窗口配置健壮性** — `tnt.notify_aggregate_ms` 非正值回退默认，避免静默关闭防刷屏

### ♻️ 重构
- 移除最后一名玩家离开时的维护提示（`server_maintenance_hint` 模板及通知逻辑）
- 移除模板 `role_alias` / `role_groups` 配置，权限组显示名统一收敛至 `RankService.groupDisplayName`，删除模板系统内重复维护的映射
- 统一在线玩家列表格式（`OnlineListFormatter`：玩家名、OP 标记、游戏模式、权限组），`$l` 命令与上下线广播共用同一事实源

### ✅ 测试
- 新增 LuckPermsBootstrap / LuckPermsPromoter / PermissionStore / RankService / RankCommandService / ReviewService / ReviewCommandService / EntityTeleportPolicyService / TeleportBowFlightTracker / ForceLoadedChunkLease 等测试
- 累计 885 个测试用例（`@Test`）

### 📝 文档
- README / README.zh-CN 同步最新功能
- docs/features.md 对齐最新逻辑（TNT 聚合、实体传送策略、GeoIP 告警、权限组显示、配置项）

---

## [1.0.15] - 2026-08-06

### 🐛 修复
- **GeoIP 内网 IP 误拦截** — 内网/私有地址（192.168.x / 10.x / 172.16-31.x / 127.x / 100.64.x 运营商大内网 / IPv6 内网）直接放行，不触发 GeoIP 查询。此前 geojs.io 无法解析私有段返回未知国家码，在 `allow_country_code` 白名单模式下会误拦截内网玩家。公网 IP 仍正常走 GeoIP 区域检查（TDD：9 个测试覆盖）。

---

## [1.0.14] - 2026-08-06

### 🚀 新功能
- **结构化批量投递健康检查** — `/bot` 状态升级为结构化输出（`enabled httpOk wsOk`），批量投递后健康校验。
- **TNT 配置热重载** — TNT 保护配置改为读取时解析，运行时修改立即生效，无需重启。
- **GeoIP 拦截增强** — 拦截改为阻塞等待查询结果并加超时告警，避免异步竞态导致误放行。

### 🐛 修复
- **orzdebug 调试命令不可用（#159）** — 原 `debug` 前缀被原版 `/debug` 命令抢占（Incorrect argument），改前缀为 `orzdebug` 并由 FeatureModule 注册命令，模拟群发 Bot 命令链路恢复正常。
- **传送门配置示例清理** — 移除 portals.yml 资源中的示例条目，防止首次安装误加载测试传送门。
- **shadowJar 构建警告** — 设置 duplicatesStrategy=INCLUDE，消除 Kotlin metadata 合并警告。

### ✅ 测试
- 补齐核心逻辑测试缺口（GuideBook / Tp / Debug 事件）
- 补充 OrzPlayerEventTest 覆盖 prelogin 接线逻辑

### 📝 文档
- README / README.zh-CN 更新
- 插件文档目录新增：功能测试用例（28 项）+ 端到端测试报告（2026-08-06，28/28 通过）

### ⚙️ CI/CD
- 声明 Paper 26.2 支持（保留 26.1 编译基线）
- 依赖升级：shadow 9.6.1 / spotless 8.9.0 / gradle-actions 6.2.0 / setup-java 5.6.0 / Kotlin JVM 2.4.10

---

## [1.0.13] - 2026-08-03

### ♻️ 重构
- **统一 EasyBot 网关** — 移除 NapCatQQ、Discord JDA 与飞书 Webhook 直连适配器，机器人消息统一经 EasyBot 收发。
- **简化消息链路** — 移除多适配器 Router/Manager 与旧重连管理器，由 `OrzEasyBot` 直接实现消息服务、健康状态和重连。
- **统一配置** — 删除 `bot.yml`，将命令前缀、社区入口与日志限流迁移至 `easybot.yml`。
- **固定通知路由** — 删除低使用率的 `notifications` 与 `channels` 配置；玩家状态、服务器状态、TNT、GeoIP、白名单事件固定走 PUBLIC，异常与维护事件固定走 PRIVATE。
- **入站安全** — 仅允许已配置的管理群、玩家群或管理员私聊执行 Bot 命令。

### ⬇️ 依赖
- 移除 `net.dv8tion:JDA` 及其传递依赖，缩减插件产物体积。

---

## [1.0.12] - 2026-07-09

### 🐛 修复
- **管理命令控制台执行支持** — 移除 `blacklist` / `config` 命令的 `PlayerOnlyInterceptor`，允许控制台直接执行黑名单管理和配置热重载命令。

### ⚙️ CI/CD
- **BOT_PAT 直接推送** — CI 创建的个人访问令牌（PAT）直接推送到 `main` 分支，绕过仓库规则集限制，无需通过 PR 提交 bump commit。
- **Modrinth 重复版本检测** — 分页查询参数 `?limit=10000` 确保检查所有历史版本，避免因默认 10 条限制导致漏检重复版本号。
- **Pull Request 权限补全** — bump 版本工作流添加 `pull-requests: write` 权限，支持通过 `gh` CLI 创建和处理 PR。
- **移除 force-push** — bump 版本步骤先清理已存在的远程分支再正常推送，避免 `--force` 的安全风险。

---

## [1.0.11] - 2026-07-06

### 🚀 新功能
- **EasyBot IM 网关适配器** — 新增 `OrzEasyBot` 适配器，支持通过 EasyBot IM Gateway WebSocket 协议接入 IM 平台（QQ / Discord / Lark 等），配置于 `easybot.yml`。
- **`/bot` 命令 EasyBot 重连支持** — `/bot` 命令触发重连时，除 QQ Bot 外同时检查并重建 EasyBot 适配器的 WebSocket 连接。

### 🐛 修复
- **BotReconnectionManager 异常处理** — `tryReconnectIfDisconnected` 中 `onReconnect.run()` 抛出的异常不再阻断后续重连逻辑，正确记录重连状态。
- **BotReconnectionManager 测试修复** — `tryReconnect_qqDisabled_doesNothing` 测试修正为验证 `enable_qq_bot=false` 时方法提前返回行为。

### 📝 文档
- 新增 飞书 WebSocket 多实例限制说明及 EasyBot 网关平台信息

### ⬆️ 依赖升级
- `net.dv8tion:JDA: 6.4.2` → `6.5.0`
- `org.mockbukkit.mockbukkit:mockbukkit-v26.1.2` → `4.114.0`
- `com.diffplug.spotless: 8.7.0` → `8.8.0`
- `codecov/codecov-action: 5` → `7`

---

## [1.0.10] - 2026-07-05

### 🐛 修复
- **bump 版本回退 PR 方式** — 由于 main 分支有 branch protection 规则，bump 版本改为通过 PR 方式提交，直接推送到 main 会因保护规则被拒绝。

### ⚙️ CI/CD
- 版本号递增至 1.0.10

---

## [1.0.9] - 2026-07-05

### 🐛 修复
- **Modrinth 版本号唯一性检查** — 修复 Modrinth 发布因版本号重复失败的问题，bump 版本改为直接推送到 main（绕过 PR 限制）。

### ⚙️ CI/CD
- 版本号递增至 1.0.9

---

## [1.0.8] - 2026-07-05

### 🚀 新功能
- **Modrinth 自动发布** — 集成 Minotaur Gradle 插件，CI 支持自动发布到 Modrinth 平台，与 Hangar 对称的重试/幂等策略。
- **项目图标** — 添加 `assets/avatar.png` 项目图标，并嵌入 README 标题。
- **orzmc-api 模块独立测试** — 为 orzmc-api 纯 Java 模块补充独立测试套件。
- **README 自动同步** — 发布时自动将 README.md 同步至 Modrinth 和 Hangar 项目页面。

### 🔧 重构
- **统一 SemVer 版本号** — Hangar 与 Modrinth 统一使用标准 SemVer 版本号格式，消除两套不兼容的版本字符串。
- **代码质量提升** — JaCoCo 覆盖率阈值提升，新增 Codecov 集成，修复 6 项代码质量问题。

### 🐛 修复
- **server_maintenance_hint 模板顺序** — 交换 MOTD 与提示信息顺序，MOTD 显示在上方。
- **bump-version 失败处理** — 当 PR 创建失败时正确退出而非静默继续。
- **CI 触发修复** — push 事件跳过 PR comment 步骤，避免空操作报错。

### 📝 文档
- 新增 `docs/features.md`（完整的插件功能清单文档，14 个模块详细说明）
- 新增 `docs/publishing-platforms.md`（发布平台运维手册，含 Hangar / Modrinth 配置、Token 管理、发布检查清单）
- 合并 CONTRIBUTING.md、docs/development.md、docs/governance.md 为统一贡献指南
- 清理 images/ 中 4 个废弃文件（architecture.png、architecture.mmd、gradle_build_guide.png、puppeteer.json）
- 更新 publishing-platforms.md（完整重写，对齐当前发布配置）
- README.md 持续更新（功能表格、项目图标、贡献链接）

### 📄 许可
- 添加 GPL-3.0 开源许可证

### ⚙️ CI/CD
- bump-version 步骤在 PR 创建失败时正确退出而非继续执行
- 为 main 分支添加 push 触发构建

### ⬆️ 依赖升级
- `backup-core: 0.1.5` → `0.1.6`

---

## [1.0.7] - 2026-07-03

### ⚡ 性能优化
- **CI 工作流优化** — 去重测试执行、减少 `clean` 的过度调用、添加 Gradle 缓存、合并 release 流程到 publish 工作流。

### 🐛 修复
- **Hangar 发布重试** — 添加指数退避重试逻辑（3 次，20s / 40s / 60s），处理 504 Gateway Timeout。
- **bump 版本 PR 权限** — 为 bump 步骤添加 pull-requests 写入权限。
- **bump 分支处理** — force-push bump 分支，支持已有 PR 时自动跳过。
- **CI 门禁修复** — publish.yml 补全 write 权限声明。

### ⚙️ CI/CD
- 合并 release.yml 到 publish.yml，统一发布流程
- Add Gradle caching to speed up CI builds

---

## [1.0.6] - 2026-07-03

### ⚙️ CI/CD
- 修复 publish workflow 版本号和环境变量问题
- 调整 CI 触发条件

---

## [1.0.5] - 2026-07-03

### ⚙️ CI/CD
- 版本号递增（无代码逻辑变更）

---

## [1.0.4] - 2026-07-03

### ⚙️ CI/CD
- **移除阿里云 Maven 镜像** — 解决国内 CI 因阿里云镜像 502 导致的构建阻断，恢复从 Maven Central 直接拉取依赖。

---

## [1.0.3] - 2026-07-03

### 🐛 修复
- **deprecation / removal 警告** — 解决 Paper API 废弃方法和已移除方法的编译警告。
- **orzmc-api Javadoc** — 补充公开 API 面缺失的 Javadoc 注释，修复 Javadoc 构建警告。
- **CI bump 分支** — publish workflow bump 分支改为从 `origin/main` 创建，避免本地分支状态滞后导致 PR 冲突。

---

## [1.0.2] - 2026-07-03

### 🐛 修复
- **IP 黑名单持久化** — 修复 IP 黑名单在服务器重启后为空的问题（BlacklistService 加载逻辑修正）。
- **CI bump 版本 PR** — 发布后 bump 版本因分支保护规则导致 CI 失败，改为通过 PR 方式提交 bump commit。

### ⚙️ CI/CD
- publish.yml 增加 permissions 显式声明

---

## [1.0.1] - 2026-07-02

### 🚀 新功能
- **IP 黑名单机制** — 新增 `/blacklist` 命令（别名 `/bl`）和 `$d` 机器人命令，支持添加/移除/查看 IP 地址黑名单，匹配的玩家将被禁止加入服务器。黑名单存储于 `config.yml` → `ip_blacklist` 段。
- **Bot 命令统一分派** — 重构 `BotCommandService`，消除三条代码路径分叉，所有 `$cmd` 指令（`$a`, `$r`, `$b`, `$o`, `$e`, `$l`, `$w`, `$h`, `$d`）统一经 `parse()` 方法分派。
- **`$cmd ?` 查询指令用法** — 支持在 Bot 命令后加 `?`（或 `？`）查询该命令的具体用法说明（如 `$a ?`）。
- **指令帮助信息（游戏内）** — 使用 Brigadier 直接注册命令后，游戏内命令帮助（`/help`）正确显示参数结构，不再显示多余的 `[args]` 标记。
- **世界目录结构文档** — 新增 `docs/world-directory-structure-comparison.md`，详细对比旧版 Paper、新版 Paper（26.1+）和 Vanilla 的世界目录结构差异。

### 🔧 重构
- **命令注册迁移** — 从旧的 `CommandMap API` + `CommandBinder` 迁移到 Paper 26.1 官方 `LifecycleEvents.COMMANDS` + Brigadier `LiteralCommandNode` 注册。Tab 补全支持 subcommand 名称自然提示。
- **死代码清理** — 删除未使用的命令类（`OrzBotStatus`, `OrzGuideBook`, `OrzMenuCommand`, `OrzPortalCommand`, `OrzTPBow`）、命令绑定类（`CommandBinder`, `BasicCommandAdapter`, `TabCompleterDelegate`）和拦截器执行器（`InterceptorExecutor`），共删除 444 行死代码。
- **配置重命名** — `whitelist.kick_message.player_group_id` → `whitelist.kick_message.qq_group_id`（兼容旧 key，自动读取）。

### 🐛 修复
- **`WorldMaintenanceService.backup` dryRun 参数修复** — 备份功能 dry-run 模式因参数传递错误失效的问题。
- **Brigadier 命令帮助信息显示** — 修复 `[args]` 在帮助中错误显示的问题，改为干净的无参数 literal。
- **本地开发版本号修复** — 改为固定 `{version}-dev`，移除时间戳后缀，避免 CI 产物冲突。

### ⬆️ 依赖升级
- `backup-core: 0.1.4` → `0.1.5`

### 📝 文档
- 新增 `docs/world-directory-structure-comparison.md`
- README.md、架构文档持续更新

### ⚙️ CI/CD
- Release 成功后自动递增 patch 版本号并提交到 main
- PR 产物调整为 `-pr-#{PR_NUMBER}-{run_number}` 格式

---

## [1.0.0] - 2025-07-26

### 🚀 初始发布
OrzMC 插件首次正式发布，支持 PaperMC 服务器。

### 核心功能
- **多平台 Bot 系统** — 集成 QQ（WebSocket/NapCatQQ）、Discord（JDA）、飞书（Webhook）三端
- **白名单管理** — 强制白名单、Bot 命令远程增删（`$a` / `$r` / `$w`）、不活跃玩家自动清理
- **跨服传送门** — `/portal` 命令创建/移除 4×5 黑曜石传送门，跨服 transfer 跳转
- **TNT 保护** — 爆炸防护 + 区域白名单 + 放置冷却 + 爆炸群聊通知
- **安全控制** — GeoIP 国家限制访问、IP 黑名单（精确/CIDR/通配符）
- **传送弓** — `/tpbow` 获得传送弓，射箭传送 + 安全落点检测
- **世界维护** — `$b` 一键备份、`$o` 地图优化、维护模式 MOTD
- **玩家通知** — 加入/退出/踢出推送（含坐标、世界、角色信息）
- **新手指南书** — 首次进服自动发放，YAML 配置内容
- **运行时配置** — `/config` 命令热重载 24 项配置，无需重启
- **Bot 命令** — `$l` 在线查询、`$h` 帮助、`$e` 执行控制台、`$d` 黑名单管理

### 🔧 架构
- 六边形架构（Ports & Adapters），手工 DI
- 多模块拆分（orzmc-api + platform）
- 命令拦截器链（PlayerOnly / AdminOnly / Cooldown）
- 8 个通知模板 + 变量替换系统

### 📝 文档
- 完整 README、架构文档、配置说明
- 目录结构对比文档
- CLAUDE.md 项目指引

### ⚙️ CI/CD
- GitHub Actions 构建/测试/发布流水线
- Hangar 平台自动发布（Snapshot + Release）
- Tag 驱动版本发布（严格 SemVer）
- Dependabot 自动依赖升级
