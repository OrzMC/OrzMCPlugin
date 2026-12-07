# OrzMC 插件功能清单
> **状态：现行**（功能清单唯一权威；bot 平台操作手册见 `docs/manuals/`，§2 为概览与索引） ｜ **最后更新**：2026-09-16

> 多平台机器人集成的 Paper / Folia 服务器管理插件
>
> 本文档系统梳理插件的所有功能模块，方便用户快速了解插件能力。
>
> **运行环境**：Paper 26.x 或 Folia（`folia-supported: true`，同一 JAR 双运行时兼容）。

---

**目录**

| § | 主题 |
|---|------|
| [一、白名单管理](#一白名单管理) | 强制白名单 / 踢出提示 / Bot 命令 / 不活跃清理 |
| [二、多平台 Bot 系统](#二多平台-bot-系统) | 平台支持 / Bot 命令 / 通知 / 健康 / 接入手册索引 |
| [三、跨服传送门](#三跨服传送门) | 传送门创建/删除/跨服 |
| [四、TNT 保护系统](#四tnt-保护系统) | 放置/重生锚/爆炸通知 |
| [五、安全与访问控制](#五安全与访问控制) | GeoIP / 访问规则 / guard / chat / 限流 / 加固 |
| [六、传送弓 🏹](#六传送弓-) | 获取 / 传送逻辑 / 实体策略 |
| [七、世界维护（备份与优化）](#七世界维护备份与优化) | 备份 / 优化 / 进度 / 维护体验 |
| [八、加入/退出/踢出通知](#八玩家加入退出踢出通知) | 推送内容 / 模板 |
| [九、新手指南书 📖](#九新手指南书-) | 自动发放 / 内容 |
| [十、运行时配置管理](#十运行时配置管理) | /config 命令 / 可配置项 |
| [十一、游戏内指令总表](#十一游戏内指令总表) | 指令速查 |
| [十二、OrzMC 菜单（开发中）](#十二orzmc-菜单开发中) | 箱子 GUI |
| [十三、基础设施能力](#十三基础设施能力) | 跨模块能力 |
| [十四、配置插件](#十四配置插件) | 配套插件说明 |
| [十五、权限管理系统](#十五权限管理系统rank--review) | LP 权限链 / 审核晋升 / prison |
| [十六、插件自更新](#十六插件自更新) | Hangar 检查更新 |

---

> **测试与质量**：
> - 测试策略 / 质量体系：[quality-testing-plan.md](quality-testing-plan.md)
> - 自动化 E2E 套件：`e2e/`（`run-all.sh`，01-06 用例：Bot 命令/玩家命令/安全拦截/备份维护/群消息/权限审核）——详见 [e2e/README.md](../e2e/README.md)
> - 历史手工用例与验收快照（已归档）：见 [docs/README.md](README.md)「历史快照」节

---



## 一、白名单管理

### 1.1 强制白名单
- 启动时自动开启服务器白名单（`whitelist.force_whitelist`，默认 `true`）
- 未添加到白名单的玩家无法进入服务器
- 检测到白名单被意外关闭时，通过 Bot 发送告警通知

### 1.2 踢出提示消息
- 非白名单玩家被踢出时显示自定义消息
- 支持配置 QQ 群号、Discord 邀请链接（可点击）、最多 5 个联系方式（名称 + 平台）

### 1.3 Bot 命令管理
- `$a <玩家>` — 添加玩家到白名单（支持批量：空格或逗号分隔）
- `$r <玩家>` — 从白名单移除玩家（支持批量）
- `$w` — 查看白名单列表（分页显示，带在线/离线状态）

### 1.4 不活跃玩家清理
- `$w` 命令触发清理超过 N 天（默认 90）未上线的白名单玩家
- 自动踢出当前在线的被移除玩家

---

## 二、多平台 Bot 系统

### 2.1 支持的平台

插件提供**双通道**接入多平台 IM（方案：[docs/dev/im-gateway-inhouse.md](dev/im-gateway-inhouse.md)）：

- **EasyBot 网关（默认，`backend: easybot`）**：外部网关服务统一接入 QQ、Telegram、Discord、飞书和微信；
  EasyBot 使用 WebSocket 向插件推送入站消息，插件通过 HTTP API 发送回复和服务器通知（手册 [`docs/manuals/bot-easybot.md`](manuals/bot-easybot.md)）；
- **内置直连（`backend: builtin`，QQ / 飞书 / Telegram / Discord 已落地）**：插件直连各平台官方 API（QQ/Discord WS 网关 + REST，飞书长连接 WS，Telegram 长轮询），不再依赖外部网关进程；
  业务层命令/通知语义与 EasyBot 通道完全一致。⚠️ 会话值体系不同：EasyBot 通道用后台 Target（`<bot_id>:<chatId>`，如 `qq_orzmc:A57A…`；单实例且 bot id == 平台名时 `qq:<chatId>` 亦可，见 §2.5），builtin 通道用**平台原生会话标识**（QQ 为 `group:<OpenID>` / `user:<OpenID>`，飞书为 `group:<chat_id>` / `user:<chat_id>`，Telegram 为 `group:<chat_id>` / `user:<chat_id>`，Discord 为 `group:<channel_id>` / `user:<user_id>`；接入手册见 §2.5 索引）——切 backend 后需按新通道重新绑定会话。

> 两通道的**全量差异、优缺点与实例多开能力**（多平台并行 / 同平台多 bot / 多台服务器共用机器人）见
> [双通道选型对比](manuals/channel-comparison.md)。

### 2.2 Bot 命令一览

所有命令使用可配置前缀（config.yml `bot.cmd_prompt_char`，默认 `$`；v12 前位于 easybot.yml，启动自动搬迁），在命令后加 `?` 可查看详细用法。

| 命令 | 功能 | 权限 |
|------|------|------|
| `$l` | 查看在线玩家 | 通用 |
| `$w` | 查看/清理白名单 | 通用 / 管理员 |
| `$h` | 查看帮助信息 | 通用 |
| `$a` | 添加白名单 | 管理员 |
| `$r` | 移除白名单 | 管理员 |
| `$b` | 触发世界备份 | 管理员 |
| `$o` | 世界优化 | 管理员 |
| `$e` | 执行控制台命令，输出完整回传群聊（含异步输出，日志窗口捕获 + 噪音过滤 + 30 行截断） | 管理员 |
| `$v` | 查看/处理审核申请（`$v l` 列表 / `$v y`/`yes` 通过 / `$v n`/`no` 拒绝；同名多类型申请用 `$v y <typeId> <玩家>`） | 管理员 |
| `$p` | 权限升降级（`$p u`/`up` 升级 / `$p d`/`down` 降级，default→member→builder→admin） | 管理员 |
| `$d` | 访问规则管理（`$d <IP>` / `$d -<IP>` 黑名单；`$d player <type> <value>` 加 / `$d -player <type> <value>` 删玩家名规则；type: `exact`/`prefix`/`suffix`/`contains`/`glob`/`regex`） | 管理员 |

### 2.3 通知系统

插件将服务器事件实时推送到 Bot 群/频道：

- **玩家事件**：加入、退出、踢出（含坐标、世界、权限组、在线人数）
- **安全事件**：TNT 爆炸告警（突发聚合）、GeoIP 拦截告警、GeoIP 上游异常告警（私信管理员）
- **维护事件**：备份/优化进度（阶段、百分比、速率、ETA）
- **系统事件**：服务器启动/停止、异常告警、白名单开关告警
- **权限事件**：晋升申请提交/撤回/通过/拒绝、权限升降级通知

所有通知消息通过 **可配置模板** 渲染（50 余个消息模板，涵盖事件通知、Bot 命令反馈、审核/晋升与维护进度），支持变量替换。

### 2.4 Bot 健康状态

- 游戏内 `/bot` 命令查看 **EasyBot 通道**（backend=easybot）连接状态：`enabled`、`http`（Ok / Unknown / NotOk）、`ws`（Ok / NotOk）三个彩色状态词，http 与 ws 异常时可点击跳转 `/bot http`、`/bot ws` 查看详情
- backend=builtin 时改用 `/config im status` 查看通道健康（含平台连接/绑定/未绑定候选）
- 执行命令时自动尝试重连 WebSocket

### 2.5 接入手册（操作手册见 docs/manuals/）

> 完整的分步接入/验收手册已独立到 [`docs/manuals/`](manuals/README.md)：**先读** [`bot-builtin-common.md`](manuals/bot-builtin-common.md)
> （builtin 公共骨架：backend/im.yml/bind 命令/通用 FAQ），再接目标平台册。本清单只做概览与索引。

| 通道 | 手册 | 适用 |
|------|------|------|
| EasyBot 网关（默认 `backend: easybot`） | [`bot-easybot.md`](manuals/bot-easybot.md) | 已部署 EasyBot 网关（QQ/TG/DC/飞书/微信） |
| 双通道选型对比 | [`manuals/channel-comparison.md`](manuals/channel-comparison.md) | **选通道前先读**（差异/优缺点/多开） |
| 内置直连公共骨架 | [`bot-builtin-common.md`](manuals/bot-builtin-common.md) | **先读**（会话模型/bind 命令/proxy） |
| · QQ | [`bot-qq.md`](manuals/bot-qq.md) | 开放平台机器人（WS 网关） |
| · 飞书 | [`bot-feishu.md`](manuals/bot-feishu.md) | 企业自建应用（长连接 WS） |
| · Telegram | [`bot-telegram.md`](manuals/bot-telegram.md) | BotFather bot（长轮询，免公网入站） |
| · Discord | [`bot-discord.md`](manuals/bot-discord.md) | 开发者门户 bot（Gateway WS） |

要点速记：

- **会话绑定**（三类）：`admin_group` 管理群 / `player_group` 玩家群（空则降级发管理群）/ `admin_dm` 管理员私聊——存于 `im_bindings.yml`，由 `/config im bind` 写入，**即时生效**；
- **绑定命令仅控制台/游戏内 op**（D10）；未绑定会话消息只进控制台日志与 `/config im status` 候选（D11，可直接复制 bind 命令）；
- **`im.yml` 改动（backend/凭据/代理）需重启生效**；一个平台凭据只允许一个实例消费事件（R3）；
- **网络代理**（D13，公共骨架 §4）：Telegram/Discord 国内服务器出墙必需；QQ/飞书海外部署可配代理回国；不配一律直连。

---
## 三、跨服传送门

### 3.1 创建传送门
- 命令：`/portal <host> [port]`
- 在玩家当前位置生成下界合金风格传送门（4×5 黑曜石框架）
- 传送门上方生成文字标签显示目标服务器地址

### 3.2 删除传送门
- 命令：`/portal remove <host> [port]`
- 清除对应传送门方块及文字标签
- 需要 OP 或 `orzmc.admin` 权限

### 3.3 跨服传送
- 玩家走进传送门触发 Paper `transfer` 指令，跨服传送
- 集成 LoginSecurity 插件，**未登录玩家禁止使用传送门**
- 传送门数据持久化到 `portals.yml`

---

## 四、TNT 保护系统

### 4.1 放置控制
- 全局开关：`tnt.enable` 控制是否允许放置/激活 TNT（默认关闭）
- 区域白名单：可在指定世界 + 坐标范围内允许 TNT
- 放置冷却：每玩家默认 5 秒冷却（`tnt.place_cooldown`）

**`tnt.whitelist` 语义**（三者互斥）：

| 写法 | 效果 |
|------|------|
| `enable: true` | 全图放行 TNT，`whitelist` 被忽略 |
| `enable: false` + `whitelist: []` | 全图禁止 TNT（默认行为） |
| `enable: false` + 有区域条目 | 只在列出的区域内放行 TNT，区域外仍禁止 |

- 生效的拦截点：TNT 的**放置**、**点燃**（打火石/红石/火焰蔓延）、**发射器发射**（TNT 与 TNT 矿车）；爆炸本身只告警、不拦截。
- **重生锚不受 `whitelist` 控制**，只由 `enable_respawn_anchor` 单独开关。
- 坐标**含边界**；`min`/`max` 写反会自动交换；`world` 省略时默认 `world`。
- 该键为复杂类型，**不在 `/config set` 注册表中**（`/config get tnt.whitelist` 查不到），只能直接编辑 `config.yml` 后执行 `/config reload`。

**配置示例**（`config.yml` 的 `tnt:` 段）：

```yaml
tnt:
  enable: false            # 全局禁止，仅白名单区域放行
  whitelist:
    - world: world         # 世界名（可省略，默认 world）
      minX: -50            # X 下限（可大于 maxX，代码会自动交换）
      maxX: 50             # X 上限
      minY: 60             # Y 下限
      maxY: 120            # Y 上限
      minZ: -50            # Z 下限
      maxZ: 50             # Z 上限
    - world: world_nether  # 可配置多个区域，处于「任一」区域内即放行
      minX: 0
      maxX: 32
      minY: 0
      maxY: 255
      minZ: 0
      maxZ: 32
```

**`tnt.exempt_entities`**（爆炸通知豁免实体，属通知配置、不影响拦截）：`config.yml` 中**已显式列出默认 11 项**
（CREEPER / FIREBALL / BREEZE / WIND_CHARGE / BREEZE_WIND_CHARGE / ENDER_DRAGON / END_CRYSTAL / WITHER /
WITHER_SKULL / SLIME / STRAY），可直接增删（**完全替换**，不是叠加）。空值语义：写 `[]` = 不豁免任何实体；
删掉整个键 = 回内置默认。同为手改 YAML 键，非法 `EntityType` 名被忽略。

### 4.2 重生锚控制
- 独立开关 `tnt.enable_respawn_anchor` 控制是否允许放置重生锚

### 4.3 爆炸通知
- 所有方块/实体爆炸事件自动通知到 Bot，通知附带爆炸坐标
- 可配置豁免实体（默认：苦力怕、火球、风弹、末影龙、末地水晶、凋灵、凋灵骷髅、史莱姆、流浪者等）
- **突发聚合防刷屏**：同一区域（128×128×64 方块）+ 同类型事件在聚合窗口内合并，窗口尾部只发一条告警（带 `×N` 次数与首个事件坐标）；批次内事件不立即发送，避免「立即发送 + 尾部汇总」双条刷屏
- 聚合窗口由 `tnt.notify_aggregate_ms` 控制（默认 3000ms），既是突发合并也限制持续刷屏频率
- 方块爆炸统一归并为「方块爆炸」标签，不再按方块材质拆分
- 上下线消息限流由 `player_notify.window_ms`（1s 聚合窗口）承担（`tnt.notify_throttle_ms` 已废弃移除）

---

## 五、安全与访问控制

### 5.1 GeoIP 国家限制
- 玩家登录前异步查询 IP 地理位置
- 仅允许配置的国家代码（`allow_country_code`）通过；未配置时放行所有 IP
- 内网/私有地址（RFC1918、环回、CGNAT、链路本地及 IPv6 内网段）直接放行，不触发 GeoIP 查询
- **多源兜底（2026-11，开关 #538）**：`providers` 按顺序依次尝试（默认 `geojs → countryis`；均 HTTPS、免 key、无需付费），
  首个拿到国家码的胜出——单源超时/限流不再直接导致登录失败（之前只打一家，上游抖动就成了「把正常玩家踢掉，重试一次才进来」）
  - **默认链为什么是这个顺序（2026-12 实测）**：在 **生产主机容器内**用插件同参数（connectTimeout/requestTimeout 2000ms、每次新建客户端= 冷连接）各打 40 次：
    `geojs` 40/40、p50 614ms / p95 645ms；`countryis` 40/40、p50 706ms / p95 735ms，但 `api.country.is` 对 Cloudflare/Quad9 等 anycast 段直接返 **404**（等于白吃一个预算槽）；
    `ipwho.is` 只有 **36/40**（4 次 `HttpConnectTimeoutException` ≈2s）+ 免费额度有限 → 默认不启用。两家成功率相同时，把「延迟更低且不返 404」的放前面。
    如需「商业条款最明确 / 可自托管」优先，改成 `[countryis, geojs]` 即可（国家码结果一致）。
  - 单源超时 `per_provider_timeout_ms`（默认 2000ms，上限 2500）；查询总预算自动卡在登录决策窗（5s）内，用尽即切下一家/失败，**绝不因多试几家把窗撑爆**
    - **单源耗时是真的单源**（2026-12 修正）：每次尝试另加一层硬上限，否则 `AsyncHttp` 看门狗的 +1s 余量会让「主源卡住」吃掉几乎整个预算、兜底源只剩几百毫秒（线上实测：`countryis: TimeoutException; geojs: HttpConnectTimeoutException` → fail-close 踢人）
    - **简易熔断**：同一源连续失败 2 次 → 1 分钟内排到链尾（仍可尝试，只是不再占链头吃预算），成功一次即复位
    - 为什么是 2000ms：实测一次冷连接（低频登录必然冷）的 DNS + TCP + TLS + 响应要 0.7~1.0s，1.2s 只剩毫厘余量
  - 解析失败的**短缓存** `failure_cache_seconds`（默认 5s）：上游抖动时同一 IP 不反复重试（否则配额被打光更慢恢复），成功结果仍缓存 12h；
    过长（曾为 30s）会让玩家重连必然失败，观感就是「连续几次解析失败」
  - **历史国家码兑底** `history_days`（默认 30 天，0 = 关闭）：解析失败（两家源都超时/无数据）时，
    用**该 IP 上次成功解析到的国家码**代替，照旧过白名单。2026-12 线上验收日志：
    `geojs: timeout(2150ms 单源硬上限…); countryis: timeout(2150ms…)`（一次几秒的 DNS/连接抖动同时打中两家），
    7 秒后同 IP 又 `702ms` 查到了——老玩家不该为这 7 秒被 fail-close 踢掉。
    安全性：键是 **IP**（不是玩家），同一 IP 的国家码几乎不变；比全局 `fail_open`（地区不明的所有人都放行）安全得多。
    存储 `plugins/OrzMC/geoip-history.json`（**重启不清空**——线上那次误踢正是「刚换版本重启、内存缓存为空」）。
    日志：`[geoip] <ip> → CN（历史记录 3 天前，本次解析失败: …）`。
  - **启动预热**：插件启用后在后台打一次真实查询，日志出现 `[geoip] 预热成功（geojs，650ms）` 或
    `[geoip] 预热失败（出口可能异常…）`——出口问题在启动时就能看到，且重启后首个登录不再吃 1.6~1.7s 冷启动延迟。
  - 日志可观测（成功也打 INFO，便于统计成功率）：`[geoip] <ip> → CN（countryis，820ms）` / `[geoip] <ip> → CN（主源失败，兜底源 geojs，1963ms）` /
    `[geoip] <ip> 解析失败（按 fail-close 拒绝）: countryis: timeout(2150ms 单源硬上限：DNS 或连接建立卡死); geojs: HttpConnectTimeoutException(HTTP connect timed out)`
  - 通知不重复：fail-close 拒绝只发一条 `geoip_unverifiable`（不再额外发 `exception_alert`）；fail-open 放行才发 `exception_alert`
- **决策：不内置离线 IP 库**（2026-11 评估结论）——做过体积与维护成本测算（DB-IP Lite country 原始 mmdb 8.12 MB /
  自建紧凑表 2.18 MB，jar 3.3 MB 分别涨到 ≈7.5 MB 与 ≈4.6 MB），但**月度数据刷新流程 + CC BY 署名义务 +
  判定口径变化需复核白名单**会让项目复杂度与长期维护成本不可控，故**明确不做**。需要「少依赖第三方」时改用：
  ① 自建 `country.is`（开源，Docker）后把 `geoip.providers` 指向自己的域名；② 调整 `providers` 顺序/增删源；
  ③ 网络受限机房见 [`manuals/geoip-restricted-network.md`](manuals/geoip-restricted-network.md)——
  **保持 fail-close**，不用 `fail_open` 换可用性（那会把地区不明的玩家放进来）。
- 所有源都失败/返回空国家码时默认 **fail-close 拒绝进入**（安全优先）。`geoip.fail_open` 仅作**调试/应急**开关：
  置 `true` 会把「地区未能验证」的玩家放进来（等于地区限制失效），**生产环境建议保持 `false`**；网络受限请按
  [`manuals/geoip-restricted-network.md`](manuals/geoip-restricted-network.md) 处理，拦截与放行均私信告警管理员（1 分钟限频，日志始终保留完整现场），告警不入玩家群
- 被拒玩家踢出消息中显示其所在国家及允许的国家列表；拦截时 Bot 推送通知

### 5.2 访问规则
- 运行时规则持久化于 `access_rules.yml`（取代旧 `ip_blacklist.yml`，存量数据不自动导入）
- IP 黑名单支持多种匹配模式：
  - 精确 IP：`192.168.1.1`
  - CIDR：`192.168.1.0/24`
  - 通配符：`10.*`、`192.168.*`
- 玩家名规则支持：
  - 精确匹配：`exact Steve`
  - 前缀：`prefix bot_`
  - 后缀：`suffix _alt`
  - 关键词：`contains admin`
  - glob：`glob Steve*`
  - 正则：`regex ^bot\d+$`
- 玩家名匹配默认大小写不敏感；离线模式下玩家名由客户端上报，名称规则适合反滥用/风控，不能替代 UUID 或 IP 作为强安全边界
- 管理方式：
  - 游戏内命令：`/blacklist list|add|remove <pattern>`，玩家名规则为 `/blacklist add|remove player <type> <value>`（别名 `/bl`）
  - Bot 命令：`$d <IP>` / `$d -<IP>`，玩家名规则为 `$d player <type> <value>` / `$d -player <type> <value>`（`<type>` 支持 `exact`/`prefix`/`suffix`/`contains`/`glob`/`regex`，示例见上方）

### 5.3 登录验证集成
- 反射调用 LoginSecurity API
- 未登录玩家不能使用跨服传送门
- 兼容 LoginSecurity 多个 API 版本

### 5.4 命令权限
- 命令可配置为仅管理员可用（OP 或 `orzmc.admin` 权限）
- 非管理员看不到管理员命令的 Tab 提示

### 5.5 危险命令拦截与审计（guard）
- 高危命令 deny-list 拦截（默认 `op` / `publish` / `seed`，支持子命令项如 `plugman reload`）：命中即阻止；`guard.notify_admins` 开启时私信管理员
- 运维命令（`stop` / `reload` / `deop` / `plugman` 等）不默认拦截——原生即受 OP 权限限制，避免管理员也无法停服/重载/管理 OP
- `guard.audit_enabled` 开启时命令审计落盘 `audit/command_audit.log`；危险命令 WARN 不再重复刷控制台，细节由审计文件承载
- 总开关：`guard.enabled`（关闭后拦截与审计全部停用）
- `guard.blocked_commands` 空值语义：`[]` = 不拦截任何命令（主动清空）；删掉整个键 = 回内置默认（`op`/`publish`/`seed`）

### 5.6 聊天反垃圾（chat）
- 聊天限流：60s 滑动窗口每玩家最多 20 条（`chat.max_messages_per_minute`）
- 链接检测（`chat.detect_links`）与重复内容检测（`chat.detect_repeat`）：命中取消消息并提示
- 提示语可配置（`chat.message`）；总开关：`chat.enabled`

### 5.7 进服限流（login_rate_limit）
- 登录防爆破：每 IP 每分钟最多 20 次登录尝试（`max_login_attempts_per_minute`）；同 IP 并发上限 5（`max_concurrent_per_ip`）
- 超限拒绝进入并提示；`notify_admins` 开启时私信管理员
- 总开关：`login_rate_limit.enabled`

### 5.8 已知漏洞加固（exploit_hardening）
- 书与笔：每本最多 100 页（`book_max_pages`）
- 物品属性：单个物品属性修饰符上限 6 个（`item_max_attribute_modifiers`）
- 实体：单区块最多 128 个**计入类型**的实体（`entity_max_per_chunk`）
- **装饰类实体豁免计数**（`entity_count_exempt_types`）：默认 8 项纯装饰/标记实体
  （`ITEM_FRAME` 物品展示框、`GLOW_ITEM_FRAME`、`PAINTING` 画、`LEASH_HITCH` 拴绳结、
  `BLOCK_DISPLAY` / `ITEM_DISPLAY` / `TEXT_DISPLAY` 展示实体、`INTERACTION` 交互实体）——
  它们**不计入**单区块实体数、自身生成也不被拦，避免地图画墙等装饰被卡服上限误伤。
  - `ARMOR_STAND`（盔甲架）**刻意不在默认内**（既是装饰也是常见卡服机载体），需要时自行加入；
  - 判定口径：`chunk.getEntities()` 中**非豁免类型**实体数 ≥ `entity_max_per_chunk` 才拒绝新生成为；
    掉落物与抛射物始终豁免（不计入也不拦）；
  - 显式写 `[]` = 不豁免任何类型（严格按总量计数）；键缺失（老配置）才回落内置默认；
  - 该键为复杂类型，**不在 `/config` 注册表内**，需手改 `config.yml` 后 `/config reload`。
- 命中自动清除异常内容/实体并可告警管理员；总开关：`exploit_hardening.enabled`

---

## 六、传送弓 🏹

### 6.1 获取方式
- 命令：`/tpbow`（别名 `/tpb`）
- 获得一把带有无限附魔的特殊弓

### 6.2 传送逻辑
- 射出的箭矢落地位置即为传送目标
- 沿箭的飞行路径 **force-load 区块**（提前约 24 格异步加载，路径不留缺口），远射时箭不会因进入未加载区块而冻结，保证命中事件正常触发、传送落点准确
- 自动检测落点安全：
  - 不在水、岩浆、仙人掌、火、细雪等危险方块中
  - 在世界高度范围内
  - 有实体站立地面 + 上方 2 格空气
- 落点不安全时自动搜索最近的**安全位置**
- 传送成功播放猫咕噜声

### 6.3 实体传送策略
- 默认**限制**命令/插件触发的实体传送（`entity_teleport_enabled: false`），仅白名单内实体可被传送，防 `@e` 选择器误用把海量实体传送到虚空/岩浆造成地图灾难
- **下界传送门穿越不受限制**（`EntityPortalEvent` 始终放行）：掉落物/矿车/船/任意生物照常过传送门
- 白名单项支持：
  - 特殊键：`TAMEABLE`（按接口判定，覆盖猫/狗/鹦鹉 + 全部马科）、`MINECART`（按接口判定，覆盖全部矿车变体）、`ENDERMAN`、`ARMOR_STAND`、`SHULKER`
  - 任意大写 `EntityType` 名（如 `VILLAGER`）
- 设为 `entity_teleport_enabled: true` 后所有实体均可被命令/插件传送
- 默认白名单（17 项，仅被动/友好实体）：`TAMEABLE` / `ENDERMAN` / `ARMOR_STAND` / `SHULKER` / `MINECART` / `VILLAGER` / `WANDERING_TRADER` / `COW` / `PIG` / `SHEEP` / `CHICKEN` / `RABBIT` / `GOAT` / `MOOSHROOM` / `AXOLOTL` / `BEE` / `IRON_GOLEM`
- `entity_teleport_whitelist` 空值语义：`[]` = 无实体可被传送（主动清空）；删掉整个键 = 回内置默认 17 项

---

## 七、世界维护（备份与优化）

### 7.1 世界备份
- 命令：`$b`（管理员）
- 执行流程：踢出所有玩家 → `save-off` → 压缩世界为 ZIP → `save-on` → 恢复服务
- 备份存储位置：**服务器核心根目录 `backup/`**（如 `~/papermc-test/backup/`，非插件数据目录）
- 目录使用：input=世界目录（`getWorldFolder()`）；backup-core 中间目录 = `backup/tempDir/`（backup-core Cleanup 阶段自动删除）；zip 直接落 `backup/`（output 父目录）；崩溃/断电残留由**启动清理**兜底（MaintenanceModule.setup 清 `backup/tempDir`）
- 自动清理旧备份，保留最近 N 个（`maintenance.backup_retention_count`，默认 5）
- ⚠️ **备份为"优化式备份"**：基于 backup-core（InhabitedTime 阈值过滤，阈值= `maintenance.optimize_tick_time_threshold` 默认 300 秒），活跃 ≤ 阈值（15 秒）的区块不进入备份 zip——备份体积远小于世界（实测 17G 世界 → zip ~1.4G），适合日常快照；如需逐字节全量，请用外部快照/全量备份工具

### 7.2 世界优化
- 命令：`$o`（管理员，需先启用 `maintenance.optimize_enabled`）
- 执行流程：踢出所有玩家 → `save-off` → 优化（剔除低活跃区块，InhabitedTime 阈值同上）→ `save-on` → 恢复服务
- input=世界目录（与备份一致）；in-place 优化（backup-core 内部临时目录处理）
- 实测（2026-08-20，裁剪后世界）：$o 31 秒完成 190,526/190,526 区块，剔除 5.6 万低活跃区块（22.8%），世界正常加载

### 7.3 进度与结果通知
- **进度**（阶段 / 百分比 / 速率 / 预计剩余）：写入服务器日志 + 同步到维护模式状态机（MOTD、登录拦截按此渲染）；不往群里刷屏
- **结果通知只回命令来源会话**：在哪个群/私聊发的 `$b` / `$o`，进度与完成/失败提示就回那个会话
  - **不做全局广播**：`notifier` 的 PUBLIC 通道是「所有已绑定的公开会话」，用它发完成通知会导致
    **飞书群发起的备份，完成提示同时出现在 QQ 群**（2026-11 实测串台）
  - QQ 长任务回执为什么仍能送达：不靠广播，而是发送前按来源消息接收时刻预判窗口、超窗自动改主动消息
    （见 [`docs/dev/qq-passive-reply-expiry.md`](dev/qq-passive-reply-expiry.md)）
  - 定时备份（`maintenance.backup_interval_hours`）的通知只进服务器日志，不打扰群聊
  - 坏块跳过汇总（`maintenance.cmd.chunk_summary`）同样走语言包（中/英），不硬编码中文
- **已完成备份/优化时再次触发**：立即收到「已有备份/优化正在进行，请稍后再试」（不再静默无响应）

### 7.4 维护期间体验
- 维护时服务器列表 MOTD 替换为自定义提示信息
- 玩家被踢出时显示维护提示

---

## 八、玩家加入/退出/踢出通知

### 8.1 推送内容
- 玩家名称（含显示名格式）
- 所在世界（支持别名映射）
- 坐标（支持缩放、精度、单位配置）
- 权限组中文名（访客 / 成员 / 建造者 / 管理员）
- 当前在线人数及在线玩家列表（每行：`玩家名(op) 游戏模式 权限组`）

### 8.2 模板定制
- 三个独立模板：`player_join`、`player_quit`、`player_kick`
- 支持变量：`{name}`、`{world_alias}`、`{online_count}`、`{x}`、`{y}`、`{z}` 等

---

## 九、新手指南书 📖

### 9.1 自动发放
- 玩家首次进入服务器时自动获得一本指南书
- 丢弃后可通过 `/guide` 命令重新获取

### 9.2 内容配置（v2 简化格式）
- 一行 = 一句话、一页 = 一个 `-` 列表；样式/链接用 3 个记号：`**粗体**`、`<u>下划线</u>`、`[文字](https://地址 '悬停提示')`
- 需要颜色或精细控制时用全写法（`text:` / `link:` + `bold` / `underlined` / `color` / `newline_count`），两种写法可混用
- 旧 `content:` 格式仍然可读；启动时自动迁移为 `pages:` 格式（原文件备份为 `guide_book.yml.bak`，迁移前做一致性回读校验，失败则保留原文件）
- 改完执行 `/orzmc config reload` 即生效（无需重启）；页数（100）/单页字符数（1024）超限时省略末尾内容并告警，不会导致 `/guide` 报错
- 格式问题（记号不成对、链接写法不完整、颜色非法等）在启动健康检查与控制台日志中带**页号/行号**上报，内容按纯文本兜底不丢

> 3 分钟上手手册（速查表 / 全写法 / 旧格式对照 / 排查清单）：[新手指南书配置手册](guide-book.md)

---

## 十、运行时配置管理

### 10.1 命令总览
`/config`（别名 `/cfg`）支持以下子命令：

| 子命令 | 功能 | 示例 |
|--------|------|------|
| `list` | 列出所有可配置项 | `/config list` |
| `get <path>` | 查看某项配置的值、类型、默认值、所在文件 | `/config get tnt.enable` |
| `set <path> <value>` | 修改并持久化配置 | `/config set tnt.enable true` |
| `reset <path>` | 恢复为默认值 | `/config reset tnt.enable` |
| `dump` | 打印完整配置树 | `/config dump` |
| `reload [name]` | 热重载指定或所有配置文件 | `/config reload` |

### 10.2 可配置项（29 项）

> **集合键空值约定**：列表型键一律「删掉整个键 = 回内置默认；显式写 `[]` = 空（不回退默认）」。
> 有内置默认的列表键（`guard.blocked_commands` / `tnt.exempt_entities` / `entity_teleport_whitelist` /
> `exploit_hardening.entity_count_exempt_types`）已在 `config.yml` 里逐项列出，直接增删即可。
> 例外：“空 = 语义状态”的键（`geoip.allow_country_code`、`tnt.whitelist` 等）不适用。
> 详细契约见 [config-schema-governance.md §3.7](dev/config-schema-governance.md)。

**白名单**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `whitelist.force_whitelist` | Boolean | true | 启用强制白名单 |
| `whitelist.cleanup_inactive_days` | Integer | 90 | 白名单不活跃清理天数 |
| `whitelist.pagination_delay_ticks` | Integer | 5 | 白名单翻页延迟（tick） |

**维护**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `maintenance.optimize_enabled` | Boolean | false | 启用地图自动优化 |
| `maintenance.optimize_tick_time_threshold` | Long | 300 | 优化触发 tick 阈值（ms） |
| `maintenance.backup_retention_count` | Integer | 5 | 地图备份保留数量 |

> **维护场景文案/进度行模板**（2026-09-02 起迁移至 templates.yml，MOTD/登录拦截/踢人统一读取）：
> `maintenance_motd_backup`（服务器地图备份中）、`maintenance_motd_optimize`（服务器地图优化中）、
> `maintenance_motd_manual`（服主手动 `/maintenance on`）、`maintenance_motd_progress_line`（追加进度行）。
> 支持占位符 `{stage}` `{percent}` `{eta}`：场景模板写入占位符即内联展示进度（不再追加独立进度行）；
> 未写占位符且场景有进度（backup/optimize）时自动追加 progress_line 行。模板缺失时用代码内置默认文案。
>
> ⚠️ **升级迁移**：旧版 `config.yml` 的 `maintenance.backup/optimize/manual_maintenance_motd` 自定义文案已废弃——
> 升级后需手动把自定义值搬运到 `templates.yml` 的 `maintenance_motd_*` 对应键；且不再支持
> `/orzmc config set` 修改 motd 文案（该路径已移出注册表），请直接编辑 `templates.yml` 后执行 `/config reload` 生效。

**TNT**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `tnt.enable` | Boolean | false | 启用 TNT 放置检测 |
| `tnt.enable_respawn_anchor` | Boolean | false | 启用重生锚检测 |
| `tnt.place_cooldown` | Integer | 5 | TNT 放置冷却（秒） |
| `tnt.notify_aggregate_ms` | Long | 3000 | TNT/爆炸告警聚合窗口（毫秒） |

> `tnt.whitelist`（区域白名单）与 `tnt.exempt_entities`（爆炸通知豁免实体）为复杂类型，**不在 `/config` 注册表内**，需手改 `config.yml`（示例见 [§4.1](#41-放置控制)）。

**插件自更新**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `update.enabled` | Boolean | true | 自更新总开关（false 后不再自动检查；`/update check\|now` 仍可手动使用） |
| `update.channel` | String | release | 更新通道：release（正式版）/ beta（开发版） |
| `update.check_interval_hours` | Long | 12 | 自动检查间隔（小时）；0 = 仅启动后检查一次 |
| `update.auto_download` | Boolean | false | 发现新版本自动下载到 plugins/update（重启生效） |

**上下线通知**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `player_notify.enabled_join` | Boolean | true | 上线消息通知开关 |
| `player_notify.enabled_quit` | Boolean | true | 下线消息通知开关 |
| `player_notify.enabled_kick` | Boolean | true | 被踢消息通知开关 |
| `player_notify.window_ms` | Long | 1000 | 上下线通知聚合窗口（毫秒） |
| `player_notify.max_list_items` | Integer | 6 | 聚合摘要最多列出的玩家数 |

**命令策略**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `command_policies.tpbow.cooldown_secs` | Integer | 3 | 传送弓冷却（秒） |
| `command_policies.tpbow.admin_only` | Boolean | false | 传送弓仅管理员 |
| `command_policies.menu.cooldown_secs` | Integer | 0 | 菜单冷却（秒） |
| `command_policies.menu.admin_only` | Boolean | false | 菜单仅管理员 |
| `command_policies.portal.cooldown_secs` | Integer | 5 | 传送门冷却（秒） |
| `command_policies.portal.admin_only` | Boolean | true | 传送门仅管理员 |

**聊天反垃圾**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `chat.max_messages_per_minute` | Integer | 20 | 60s 滑动窗口内最多发言条数 |

**登录限流**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `login_rate_limit.max_login_attempts_per_minute` | Integer | 20 | 60s 滑动窗口内最多登录尝试次数 |
| `login_rate_limit.max_concurrent_per_ip` | Integer | 5 | 同 IP 最大在线上限 |

**危险命令拦截**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `guard.blocked_commands` | List\<String\> | op, publish, seed | 高危命令 deny-list（小写命令名，支持子命令项）。默认仅拦提权/泄露类（op/publish/seed）；stop/reload/deop/plugman 等运维生命周期命令不默认拦截 |
| `guard.audit_enabled` | Boolean | true | 是否写 `audit/command_audit.log`；开启时 WARN 不再重复刷控制台 |

**玩家名颜色**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `rank_colors.tab_enabled` | Boolean | false | Tab 列表着色开关 |

**Bot（来源：config.yml `bot:` 段；v12 前位于 easybot.yml，启动自动搬迁）**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `bot.cmd_prompt_char` | String | $ | Bot 命令前缀符 |
| `bot.discord_server_link` | String | null | Discord 邀请链接 |
| `bot.qq_group_id` | String | null | QQ 群号 |

**模板（来源：templates.yml）**
| 配置路径 | 类型 | 默认值 | 描述 |
|---------|------|--------|------|
| `templates.locale` | String | zh-CN | 本地化语言 |
| `templates.coord.scale` | Double | 1.0 | 坐标缩放比例 |
| `templates.coord.precision` | Integer | 2 | 坐标小数位数 |
| `templates.coord.unit_label` | String | block | 坐标单位标签 |

---

## 十一、游戏内指令总表

| 命令 | 别名 | 功能 | 权限 |
|------|------|------|------|
| `/tpbow` | `/tpb` | 获取传送弓 | 通用 |
| `/guide` | — | 打开新手指南书（内容改动经 `/orzmc config reload` 即改即生效） | 通用 |
| `/menu` | — | 打开 OrzMC 菜单 GUI（开发中） | 通用 |
| `/bot` | — | 查看 Bot 连接状态 | 通用 |
| `/portal <host> [port]` | — | 创建跨服传送门 | 管理员 |
| `/portal remove <host> [port]` | — | 删除传送门 | 管理员 |
| `/blacklist list\|add\|remove` | `/bl` | IP 黑名单与玩家名规则管理 | 管理员 |
| `/config list\|get\|set\|reset\|dump\|reload` | `/cfg` | 运行时配置管理 | 管理员 |
| `/orzdebug <Bot命令>` | — | 模拟群里用户发 Bot 命令（调试用） | 通用 |
| `/rank` | — | 查看自己的权限组/时长进度/下一步可申请 | 通用 |
| `/apply [类型] [理由]` | — | 提交权限晋升申请（`/apply builder` / `/apply admin`） | 通用 |
| `/review approve\|reject <玩家>` | — | 审核通过/拒绝玩家的晋升申请 | 管理员 |
| `/update check\|now` | `/upd` | 检查/下载插件新版本（下载到 `plugins/update`，重启生效） | 管理员 |

---

## 十二、OrzMC 菜单（开发中）

> ⚠️ **状态：开发中**（占位界面，功能未完成；不影响其它模块）

- 命令 `/menu` 打开一个箱子 GUI
- 目前为占位界面，点击提示"功能开发中"
- 后续计划逐步增加快捷功能

---

## 十三、基础设施能力

| 组件 | 说明 |
|------|------|
| **Bot 消息路由** | OrzEasyBot 根据 PUBLIC / PRIVATE 统一路由至玩家群或管理员私聊 |
| **多文件配置** | config.yml、easybot.yml、templates.yml、portals.yml、access_rules.yml，支持热重载 |
| **样式系统** | 可配置颜色调色板（成功/信息/警告/错误/坐标/玩家等），CSS 十六进制色值 |
| **模板系统** | 变量替换、坐标格式化（缩放/精度/单位）、世界别名/角色别名/i18n |
| **健康注册表** | 线程安全的服务健康状态追踪 |
| **WebSocket 客户端** | 带心跳检测和自动重连的健壮 WS 客户端 |
| **限流日志** | 高频事件限流日志，防止控制台刷屏 |
| **安全调度器** | 包装 Bukkit 调度器，统一异步任务异常日志 |
| **命令拦截器链** | PlayerOnly（仅玩家）、AdminOnly（仅管理员）、Cooldown（冷却） |

---

## 十四、配置插件

插件配置文件位于 `plugins/OrzMC/` 目录：

- **config.yml** — 核心配置（白名单、TNT、维护、GeoIP、命令策略、上下线通知、实体传送、危险命令拦截 guard、聊天反垃圾、进服限流、漏洞加固）
- **easybot.yml** — Bot 通用设置与 EasyBot IM Gateway 连接配置（多平台消息路由、WebSocket + HTTP）
- **guide_book.yml** — 新手指南书内容配置（v2 简化格式：`pages` 分页 + 行记号；旧 `content` 格式启动时自动迁移并备份 `.bak`，见 [手册](guide-book.md)）
- **permission.yml** — 权限系统配置（`config` 阈值节 + `reviews` 申请记录节，运行时修改）
- **templates.yml** — 模板直通壳/样式配色/坐标格式/世界别名等数据键（通知正文已迁语言包，见 §14 语言本地化）
- **portals.yml** — 传送门数据（运行时修改）
- **access_rules.yml** — IP 黑名单与玩家名规则数据（运行时修改；取代旧 ip_blacklist.yml）

> 大部分配置可通过 `/config` 命令在运行时修改并立即生效，无需重启服务器。

### 语言本地化（i18n，P0–P7 完成）

插件内置中英双语语言包（`messages/messages_zh-CN.yml` / `messages_en-US.yml`），覆盖游戏内反馈、Bot 交互回复、群事件通知与运维命令面板：

- **默认语言**：`config.yml` 的 `i18n.default_lang`（默认 `zh-CN`；`en-US` 即整体英文）；游戏内命令反馈优先跟随玩家客户端 locale（未装码回落默认语言）。
- **Bot 平台**：可按平台配置 `i18n.platform_langs[平台]` 指定交互回复语言；群事件通知按默认语言渲染一次。
- **命令描述（/help 可见）与运维 /config 面板**：随默认语言（R1）；`$h`/`$cmd ?` 群帮助随默认语言；`/bot` 状态面板、`$e` 回显（截断提示/执行状态）与维护通知变量（mode/duration）同样随语言包渲染。
- **服主覆盖**：数据目录 `messages_custom_<lang>.yml` 覆盖同 key（即时 reload 生效；空串 = 屏蔽该条消息），升级不覆盖存量正文定制（升级链自动迁移）。
- **边界**：配置帮助说明（`/config list` 里的「说明」列）与健康报告为 admin 数据文档，保持内置中文不随语言切换。
- 多语言迁移已完成（P0–P7，随 1.0.25 发布）；历史方案见 [历史快照索引](reports/README.md)。

---

## 十五、权限管理系统（Rank & Review）

基于 [LuckPerms](https://luckperms.net/) 的玩家权限晋级系统，提供「自动晋升 + 申请审核 + 手动升降级」全链路。

### 15.1 权限链（4 级）

| 等级 | 权限组 | 中文名 | 获得方式 |
|:--|:--|:--|:--|
| L0 | `default` | 访客 | 默认（所有新玩家） |
| L1 | `member` | 成员 | **自动晋升**：在线时长达到阈值（默认 10 小时，可配置）后下次上线自动晋升 |
| L2 | `builder` | 建造者 | **申请审核**：成员提交 `/apply builder`，管理员审核通过 |
| L3 | `admin` | 管理员 | **申请审核**：建造者提交 `/apply admin`，管理员审核通过 |

玩家在任意时刻只处于一个权限组（LP track 单一事实源），升级 = 在权限链上移动一格。

### 15.2 装即用（无需手动配置 LP）

- **软依赖 LuckPerms**：无 LP 时插件照常运行（权限功能自动降级不可用，其余功能不受影响）
- **自动初始化**：有 LP 时启动自动创建 track `rank`（default→member→builder→admin）与缺失的权限组；**继承链与 track 链序由插件保证正确**——已存在但链序不一致的 track 会重建校正，已有组的继承关系与设计不符会校正 parent（**只动继承，不碰任何权限节点**），组内具体权限以线上定义为准
- 权限节点内容不内置：新组继承链落到 LP 内置 `default` 组，基础权限由各服 `default` 组定义

### 15.3 游戏内命令（玩家）

| 命令 | 说明 |
|:--|:--|
| `/rank` | 查看自己的权限组、在线时长进度、下一步可申请项（按当前组动态展示） |
| `/apply` | 查看可申请的审核类型（按当前权限组过滤） |
| `/apply builder [理由]` | 提交晋升建造者申请（需为成员） |
| `/apply admin [理由]` | 提交晋升管理员申请（需为建造者） |
| `/apply status` | 查看自己的申请历史与状态 |
| `/apply cancel <类型>` | 撤回自己的待审申请 |

### 15.4 游戏内命令（管理员）

| 命令 | 说明 |
|:--|:--|
| `/review approve <玩家>` | 通过该玩家的晋升申请（自动执行 LP 晋升，成功后通知双方） |
| `/review reject <玩家>` | 拒绝该玩家的晋升申请 |

### 15.5 群聊指令（管理员）

| 命令 | 说明 |
|:--|:--|
| `$v l` | 查看全部待审申请（含申请人当前权限组） |
| `$v y <玩家>` | 通过该玩家的申请 |
| `$v n <玩家>` | 拒绝该玩家的申请 |
| `$p u <玩家>` | 手动升级（如 `$p u 张三`） |
| `$p d <玩家>` | 手动降级 |

> 群指令与游戏内命令等效；审核/升降级结果会同步推送到群聊。

### 15.6 完整流程示例

**玩家晋升建造者**：

```
1. 玩家（成员）在线时输入：/apply builder 想用 WorldEdit 建东西
   → 收到「申请已提交，等待管理员审核」
2. 管理员在群聊：$v l
   → [晋升建造者] 张三（当前组：member）：想用 WorldEdit 建东西（刚刚 提交）
3. 管理员在群聊：$v y 张三
   → 「已通过 张三 的「晋升建造者」申请。」；LP 自动晋升为 builder
4. 玩家下次上线看到：你的权限已升级：建造者。
```

**手动升降级**：`$p u 张三`（成员→建造者）、`$p d 张三`（降一级）。不在权限链上的玩家首次升级会自动入链并直达成员。

**说明**：
- 权限组只应通过本系统（`/apply` 审核 / `$p` 升降级）管理，请勿用 `lp user X parent add` 手动叠加组，否则会造成权限判定异常
- 结案申请记录每玩家自动保留最近 10 条，历史记录自动裁剪（文件大小有上限）
- 详细设计见 [历史快照索引](reports/README.md)（权限系统二期方案 v8）

### 15.7 坐牢治理（作弊玩家隔离，prison）

作弊玩家可被强制移入独立的 `prison` 组（**不参与** default→member→builder→admin 四级 track）：

- **权限全禁**：仅保留基础连接权限，所有开放命令被执行前被拦截（`PrisonDenyInterceptor`）
- **传送牢房**：入狱即传送至 `prison.cell_location`（`world,x,y,z[,yaw,pitch]`）；未配置或世界未加载时回退玩家当前世界出生点
- **防自动回四级**：prison 玩家不参与自动晋升/申请审核，出狱后从 default 重新开始

| 命令 | 权限 | 说明 |
|:--|:--|:--|
| `/prison <玩家> on` | 管理员 | 将玩家关入监狱（LP 异步执行，结果回显命令发起者） |
| `/prison <玩家> off` | 管理员 | 释放玩家出狱 |

> prison 功能依赖 LuckPerms；无 LP 时自动降级（判定恒非囚犯）。完整权限组设计见 [permission-groups.md](permission-groups.md) 的 P0 节。

## 十六、插件自更新

插件内置自更新（默认开启），从 [Hangar](https://hangar.papermc.io/) 查询 OrzMC 新版本：

- **`update.channel`**：`release`（正式版，默认）或 `beta`（开发版 `-dev` 构建）
- 启动后经 `update.check_interval_hours`（默认 12 小时）异步检查一次；发现新版本时：
  - `update.auto_download: false`（默认）→ 控制台提示，管理员 `/update now` 手动下载
  - `update.auto_download: true` → 自动下载到 `plugins/update/`（sha256 校验通过才落盘）
- 下载完成后**重启服务器即生效**（Paper 自动替换旧 jar）；管理员可随时 `/update check` 查询状态
- 所有检查与下载均走异步线程，不卡主线程；无法识别本地构建信息等异常场景自动降级为仅提示

> 各通道最新版本以 Hangar 发布时间为准；插件本地构建时间晚于远程发布（本地更新尚未发版）时不误判。

---

> 完整信息请参阅：[README](../README.md) | [架构文档](architecture.md) | [贡献指南](../CONTRIBUTING.md)
