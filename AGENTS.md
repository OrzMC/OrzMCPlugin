# AGENTS.md — OrzMC 插件仓库统一 AI 协作指引

> **本文件是仓库 AI 指引的单一事实源**（AGENTS.md 开放标准，Claude Code / OpenAI Codex / Gemini CLI / Cursor / Cline 等主流工具均自动读取）。
> `CLAUDE.md`、`GEMINI.md`、`.cursor/rules/` 仅为各工具入口桥接，**只引用本文件，不重复内容**——新增/修改指引只改这里。
> 详细实战案例（Folia/LuckPerms 红线背景、修复时间线、测试方法论）见 `docs/dev/folia-luckperms-gotchas.md`。

## 项目是什么

**PaperMC 服务端插件**（支持 Paper + Folia）——通过 EasyBot 网关统一接入多平台机器人（QQ / Telegram / Discord / 飞书 / 微信），具备白名单管理、跨服传送门、TNT 防护、GeoIP 区域限制、权限链（LuckPerms track）与玩家审核晋升等功能。

## 构建与测试命令

```bash
./gradlew spotlessApply            # 自动格式化 Java 代码（Palantir 风格）
./gradlew spotlessCheck            # 格式检查（CI 门禁）
./gradlew test                     # 运行单元测试（JUnit 5 + Mockito）
./gradlew integrationTest          # 运行集成测试（MockBukkit，需要 Java 25）
./gradlew check                    # 完整 CI 门禁：spotless + test + integrationTest + shadowJar
./gradlew clean build              # 全量构建 + shadowJar
./gradlew runServer                # 启动本地 Paper 调试服务器（Java 25）
./gradlew runFolia                 # 启动本地 Folia 调试服务器
./gradlew foliaSmoke               # 真实 Folia 冒烟：启动 → 插件加载 → 13 条控制台断言 → 干净退出（PR 必须门禁）
./gradlew e2eLocalPaper            # 自举真实 Paper E2E：下载服务端 → 隔离起服 → 13 条控制台断言 → 干净退出（PR 必选检查）
./gradlew e2eLocalFolia            # 同上，Folia 版本；./gradlew e2eLocal -Pcore=paper|folia 为二选一入口
./gradlew e2eLocalFoliaLp          # 真实 Folia + 真实 LuckPerms（16 条断言，PR 必选检查 e2e-lp）
./gradlew e2eLocalIm               # builtin QQ + 仓库内假平台：入站群消息 → 命令 → 出站回复（PR 检查 e2e-im）
./gradlew e2eLocalPlayer           # 玩家侧：mineflayer 客户端（ViaVersion+ViaBackwards）加入/GUI/新手书/权限隔离（PR 必选 e2e-player）
./gradlew e2eLocalPerm             # 权限三档矩阵：default/member/builder + op 对照，逐档断言放行/拒绝（PR 检查名 e2e-perm；需 owner 加入分支保护 required checks 才成为硬门禁）
./gradlew e2eLocalPortal           # 村民穿越下界传送门：建 4×5 门 → 召唤 → 断言过门到地狱维度并清理（PR 检查名 e2e-portal；需 owner 加入分支保护 required checks 才成为硬门禁）
./gradlew npmCi                    # e2e 依赖（mineflayer），e2eLocalPlayer 会自动依赖它
./gradlew :orzmc-api:build         # 仅构建 orzmc-api 子模块（纯 Java，无 Bukkit 依赖）
./gradlew :orzmc-api:publishToMavenLocal  # 本地发布 orzmc-api SDK
```

注意：CI 强制使用 Java 25。如果默认 JDK 版本较高，请通过 `JAVA_HOME=/path/to/jdk25 ./gradlew ...` 指定。
**提交前必须 `./gradlew spotlessApply && ./gradlew test` 全绿。**

## 架构概览

### 模块结构（Gradle 多模块）

```
OrzMC/
├── orzmc-api/              ← 纯 Java，零 Bukkit 依赖（3 个端口 + 消息模型）
│   └── src/main/java/.../orzmc/
│       ├── core/bot/           BotInboundHandler, MessageEnvelope
│       ├── core/ports/health/  HealthStatus（只读健康查询接口）
│       ├── core/ports/server/  ServerLogger, ServerScheduler（调度抽象）
│       └── assembly/           ServiceModule, Initializable（生命周期契约）
│
├── src/main/java/.../orzmc/   ← 主模块（platform，包含全部业务逻辑）
│   ├── OrzMC.java              插件入口（继承 JavaPlugin）
│   ├── OrzServices.java        组合根（装配 6 个领域模块）
│   ├── assembly/               领域模块：
│   │   ├── PlatformModule.java     配置、服务端门面、样式、限流
│   │   ├── BotModule.java          EasyBot 机器人、通知派发、消息路由
│   │   ├── PortalModule.java       跨服传送门
│   │   ├── MaintenanceModule.java  世界备份与地图优化
│   │   ├── UpdateModule.java       插件自更新（Hangar 检查/下载，sha256 校验）
│   │   └── FeatureModule.java      所有 Feature 服务 + 命令/事件注册（Brigadier 命令注册 + 拦截器链）
│   ├── core/ports/            含 Bukkit 依赖的端口（PortalPort, ServerAccess, TypedConfigProvider 等）
│   ├── features/              业务逻辑层
│   │   ├── botcommands/       Bot 命令解析（$l/$w/$h/$a/$r/$b/$o/$e/$d/$v/$p 共 11 个，统一分派 + $cmd ? 查询）
│   │   ├── maintenance/       世界备份/优化编排
│   │   ├── whitelist/         服务器白名单管理
│   │   ├── tnt/               TNT 保护 + 区域白名单
│   │   ├── portal/            传送门业务逻辑
│   │   ├── security/          GeoIP 访问控制 + IP 黑名单管理
│   │   ├── rank/              权限链（default→member→builder→admin）：自动晋升 + 手动升降级（LP track）
│   │   ├── review/            通用审核框架（/apply 申请 / /review 审核 / $v 群指令）
│   │   ├── server/            服务端生命周期事件
│   │   └── ...                guide, menu, teleport, player, bot
│   ├── infra/                 基础设施实现
│   │   ├── config/            ConfigService + 类型化配置记录类（23 个，含 EasyBotConfig）、ConfigHealthCheck
│   │   ├── bot/               BotMessageService, BotMessageServiceProvider, OrzEasyBot
│   │   ├── ws/                RobustWebSocketClient（自动重连 + 心跳检测）
│   │   ├── net/               AsyncHttp（指数退避重试）、HangarClient（自更新查询）
│   │   ├── scheduler/         SafeScheduler（异步异常日志包装器）
│   │   └── ...                templates, paging, styles, health, binding
│   ├── commands/              Bukkit CommandExecutor 适配器（仅 OrzConfigCommand，其余已内联至 Brigadier 注册）
│   └── events/                Bukkit EventListener 适配器（玩家加入、TNT、传送门等）
```

### 核心架构模式

- **六边形架构（Ports & Adapters）**：`core/ports/` 定义接口，`infra/` 实现，`features/` 编排业务
- **手工依赖注入**：`OrzServices.assemble()` 是显式组合根，不使用 DI 框架
- **模块生命周期**：每个领域模块实现 `ServiceModule { setup(); tearDown(); }` 接口
- **循环依赖处理**：`BotModule` 实现 `Initializable.afterPropertiesSet()` 处理跨模块回引用
- **命令拦截器**：责任链模式（`guardedExec()` 包装 Brigadier `Command` 执行体，运行时按序检查 `CommandInterceptor` 链）
- **通知策略**：策略模式（`NotifierSink` 接口，测试中可用 `CapturingSink`）

### 版本号与发布规则

| 事件 | 版本号格式 | Hangar Channel | Modrinth Type | 目标 |
|------|-----------|---------------|---------------|------|
| Push → main（且含代码改动） | `{version}-dev.{GITHUB_RUN_NUMBER}` | beta | beta | Dev 快照 |
| Push tag `1.0.0` | `{version}`（纯 SemVer） | release | release | 正式发布 + GitHub Release |

- **版本语义**：beta =「已验收功能集」——push main（含代码改动）一次 = 1 个 beta；develop 永不发布；
  纯文档/CI/流程改动（`docs/**`、`*.md`、`.github/**` 等）被 paths-ignore 跳过发布；tag → release。
  分支模型与 feature/bugfix/hotfix/里程碑/发版完整流程见「开发工作流与发布」一节。
- **纯文档/CI/流程改动不发版**：`publish.yml` 对 `docs/**`、`*.md`、`.github/**` 等路径改动跳过发布
  （此类 PR 走 develop 随里程碑并 main，或 owner 特批直合 main，均不会产生 beta）；
- Tag 使用严格 SemVer，**不加 `v` 前缀**。本地构建产物为 `{version}-dev`，PR 构建产物为 `{version}-pr.{PR}.{RUN}`。

### 关键设计决策

- **无数据库**：所有状态存储在 YAML 配置文件中（portals.yml 在运行时修改）
- **无 DI 框架**：通过显式组合根进行构造器注入
- **类型化配置**：所有 YAML 访问通过 `configs/` 子包中的记录类（23 个，含 `WhitelistConfig`, `TntConfig`），附带健康检查
- **异步安全**：`SafeScheduler` 包装 Bukkit 调度器，统一异常日志
- **健康注册表**：`HealthStatus` 接口在 orzmc-api 中，`HealthAccessor` 适配器桥接实例化的 `HealthRegistry`

## 开发红线（2026-08-19 实战教训，AI 迭代必读）

### 敏感信息红线（2026-09-13 事故后新增，最高优先级）

- **本仓库是公开仓库（public）**：私钥 / 密钥 / 口令 / token **一次都不能提交**；凭据只走环境变量、本地 `run/`（已忽略）或 GitHub Secrets。
- 提交前门禁：`./gradlew check` 已包含 `checkSecrets`（扫已跟踪文件的私钥/凭据模式）；**全历史排查**用 `bash scripts/check-secrets.sh --all-history`。
- 事故处置顺序（颠倒无效）：**先轮换密钥 → 再删 HEAD → 最后（可选）重写历史**；详见 `docs/dev/security-incidents.md`（含 2026-09-13 SSH 私钥事故记录与决策表）。
- 平台真实标识（QQ 群/用户 openid、GitHub/面板 ID）也不入测试夹具与文档示例——用合成值（openid 形如 `0F1E…E1F0`）。


### Folia 线程模型（最高优先级）

- **服务器调度线程（global/region）绝不能同步等待 LuckPerms 的异步 future**（`loadUser`/`saveUser`/`track.promote` 的 `.get()/.join()`）：LP 的 future 完成回调调度回服务器同步线程执行——在 global/region 线程上同步等待等于回调排在自己后面，必自锁（实测：修复前 132s 死锁卡服；转 global 线程后仍 3s 超时）。
- **授权处理（promote/demote）必须异步化**：`ReviewHandler` 返回 `CompletableFuture<Boolean>`，LP 操作在**自己管理的异步线程**执行，审核框架异步等待结果后再落状态。服务器线程「能不能不等」是修线程问题第一问。
- **状态一致性**：授权结果与业务状态必须原子一致（LP 已晋升 + 申请仍 PENDING = 漂移，重复 approve 会越级晋升）。
- 用 `ServerFacade.runSync`（Folia GlobalRegionScheduler / Paper 主线程），勿用 removed 的 BukkitScheduler；嵌套 runSync 在已处同步线程时直接内联（`Bukkit.isGlobalTickThread()`）。
- 读路径（查当前组等）优先 `um.getUser(uuid)` 在线缓存（不阻塞、不调度）；仅离线加载才转异步。
- `done.join()` 必须带超时（`done.get(3s)`），否则调度器停摆时调用线程永久挂起。

### LuckPerms 集成

- track 节点必须创建/查询在 **global 上下文**（`ImmutableContextSet.empty()`），在线/离线上下文混存 → `AMBIGUOUS_CALL`（promote/demote 报歧义）。
- `promote/demote` 只改内存态，必须显式 `saveUser` 落库（失败视为操作失败）；操作前 `normalizeSingleGroup` 归一组。
- LP 命令经 RCON **无回显**，验证走日志或实际行为。
- 新增 LP 逻辑先看 `LuckPermsPromoterTest` 的 mock 范式。

### 群消息通知（防刷屏）

- **高频事件必须节流/聚合**：whitelist_block 曾 48 次拦截 → 48 条消息 → QQ 主动消息频控（40034100）被打爆。上下线走 3s 聚合（player_notify.window_ms），TNT 走 notify_aggregate_ms，其余用 `ThrottledNotifier`。
- `ThrottledNotifier.shouldRun` 判定+更新必须原子（`ConcurrentHashMap.compute`），多 region 线程并发时 check-then-act 有竞态。
- 限频 key 防「换马甲刷」用**全局 key**（per-player key 会放行每马甲一条）；玩家侧提示不受节流影响。
- 新增通知类型先评估触发频率：单事件直发 → 需限频/聚合。
- **长任务（分钟级）的结果通知不得走被动回复通道**（2026-11-03 事故）：QQ 被动回复窗口只有群 5 分钟 /
  单聊 60 分钟，`$b` 备份实测 25 分钟 → 完成回执被平台以 `40034005 msg_id 已过期` 拒收，且旧兜底只认
  `40034128` → 消息只打一条 WARN 就丢（备份成功、群里零通知）。规则：① 业务层用 `notifier.event` 主动通知
  （与失败通知同构）；② 平台层必须按入站时刻预判降级（`QqSender.isPassiveWindowExpired`）；
  ③ 被动报错码兜底覆盖同一语义家族（超限/超窗/msg_id 过期）。详见 `docs/dev/qq-passive-reply-expiry.md`。
- **「没有回复」也是缺陷**：命令触发的异步链路 `catch` 里必须回一句失败回执；互斥跳过也要回执
  （否则用户连发同一命令）。
- **命令触发的通知只回来源会话，禁止用 `notifier` 全局广播**（2026-11 实测串台）：`notifier.event` 的 PUBLIC
  是「所有已绑定公开会话」——飞书群发 `$b` 会把完成通知同时发到 QQ 群。要保送达请用平台层手段
  （QQ 的窗口预判/主动兜底），不要用广播换可用性。
- **EasyBot 的 target 首段是 bot 实例 id，不是平台名**（2026-12-07 多机器人事故）：EasyBot 0.0.44+ 起
  `target = <bot_id>:<chatId>`（`bots.yaml` 的 id，如 `qq_orzmc`），入站事件的 `platform` 只是 transport 类型。
  回复目标必须用事件的 `bot_id` 拼（缺失才回退平台名），**不要再写 `platform + ":" + chat_id`**——否则多机器人
  部署下入站门槛把合法消息判成陌生会话（`忽略未授权会话消息: target=qq:…`）、群指令与通知全部失效。
  配置检查同理：`easybot.platforms.<平台>.*` 的 target 首段允许 bot id（只有写了「其它平台名」才提示）。
  详见 `docs/dev/easybot-multi-bot-target.md`。

### 测试强度（变异测试，2026-11）

- `./gradlew pitest` 是**夜间专用、不进 PR 门禁**：覆盖率只说"跑过"，变异测试才说"断言够不够硬"。
- 默认跑 `features.tnt` + `features.rank`，`isIgnoreExitValue = true`（不阻塞流水线），报告在
  `build/reports/pitest/`；存活变异清单看 `mutations.csv`。首次基线 `features.tnt` **78.4%**。
- `--mutableCodePaths` / `--classPath` 是**列表参数**，必须逐条传（拼成 `a:b` 会静默 0 变异）。

### 审核/命令/测试

- `/apply` 资格预检（isEligible）：builder 申请要求当前组 member，default 组返回「当前没有可申请的审核类型」。
- AuthMe 登录完成前玩家命令被**静默拦截**（bot 自动化测试须等 spawn + /login 完成）。
- orzdebug 控制台命令**只回显日志、不发群**，无法模拟群用户命令。
- 测试服验证方法论（bot 脚本、RCON、投递查询、重启流程）见 `docs/dev/folia-luckperms-gotchas.md` §6。

## 开发工作流与发布（2026-09-04 定稿，仓库级规范）

**分支三轨**

```text
main（冻结）── 仅 owner 验收的里程碑（develop→main）与批准的热修复
develop（默认分支）── 日常开发集散地：PR 全走这里；永不直接发布
feature|fix|hotfix/<主题> ── 临时分支，从对应基线拉出，PR 合并后删除
```

| 场景 | 拉分支基线 | PR base | 合并方式 | 发布 |
|------|-----------|---------|---------|------|
| feature | `origin/develop` | develop | squash | 不发布 |
| bugfix | `origin/develop` | develop | squash | 不发布 |
| hotfix（owner 批准） | `origin/main` | main | squash（**无 auto-merge**，owner 手动合） | 1 个 beta |
| 里程碑发布 | —（PR head=develop） | main | `gh pr merge <n> --auto --squash`，CI 绿自动合 | 含代码 → 1 个 beta |
| 正式版本 | — | — | 打 SemVer tag | release 双平台 + GitHub Release |

**标准流程**

> **动分支前置（A，防 fetch 竞态 / BEHIND 误判）**：本仓库曾多次因本地 `remote.origin.fetch` refspec 只含 main
> （`+refs/heads/main:refs/remotes/origin/main`）导致 `git fetch origin develop` 不刷新 develop 引用——PR 被误判 BEHIND、
> `--force-with-lease` 因 stale tracking 被拒。动分支前先自检并全量 fetch：
> ① `git config --get-all remote.origin.fetch` 应为 `+refs/heads/*:refs/remotes/origin/*`（不是则
>    `git config remote.origin.fetch '+refs/heads/*:refs/remotes/origin/*'` 修复——克隆/换机后必查）；
> ② 一律 `git fetch origin --prune` 全量刷新（勿用裸 `git fetch origin <分支>`，会被残缺 refspec 静默坑）；
> ③ fetch 后如需验证引用新鲜度：`git rev-parse origin/develop` 与 `git ls-remote origin develop` 对比。

- **feature / bugfix**：`git fetch origin --prune && git checkout -b feature/<主题> origin/develop` → 实现（本地
  `./gradlew spotlessApply && ./gradlew test` 全绿）→ push → PR base=develop → CI（check + folia-smoke）绿 →
  squash 合并。多个 PR 在 develop 聚合，等里程碑统一验收。
- **里程碑发布（一次 = 一个 beta）**：owner 在 develop 聚合态验收 → 开 PR（base=main、head=develop）→ 执行
  `gh pr merge <编号> --auto --squash`（须用个人 token；Actions 内 GITHUB_TOKEN 无法 enable auto-merge）→
  GitHub 原生 auto-merge 在分支保护的 build/folia-smoke 绿后自动 squash 合并 → push main 触发 publish：
  含代码改动 → `{version}-dev.{run}` beta；纯 docs/`*.md`/`.github` 改动被 paths-ignore 跳过不发版。
  **拓扑冲突时改用解决分支（#320 教训，2026-09-05）**：若 head=develop 被 GitHub 判 CONFLICTING/DIRTY（开发中
  文档/代码合 develop 与 main 侧旧内容在相邻区域各自演进——与 #314 内容一致误报不同，本地 merge-tree 有真冲突）：
  ① 本地模拟确认：`git worktree add /tmp/mt origin/main` + `git merge origin/develop -X theirs`——冲突按 develop
     内容解决（main 无 develop 缺失内容时，develop ⊇ main 由反向同步保证）；
  ② 核验合并树 == develop：`git diff origin/develop --name-only` 空；
  ③ 弃 head=develop 方案，改在仓库内建 `milestone-content` 分支：
     `git checkout -b milestone-content origin/main && git merge origin/develop -X theirs`（内容同上核验）
     → push → `gh pr create --base main --head milestone-content` → `gh pr merge <n> --auto --squash`；
  ④ head 含 main 全部历史 → GitHub 判 MERGEABLE，auto-merge 正常；合并后 PR head 分支自动删除。
- **hotfix**：仅 owner 批准（线上紧急）。从 `origin/main` 拉 `hotfix/<主题>` → PR base=main（不自动合并，
  owner 手动 squash，同样产生 1 个 beta）→ **合后必须把 main 并回 develop**（见下方「main→develop 反向同步」），
  保证后续开发基线含该修复。
- **main→develop 反向同步（main 有独立提交时，已自动化）**：凡是 main 单独承载的提交（hotfix 直合、纯文档/CI
  改动直合 main、tag 版本号 bump 等），都要同步进 develop，保证 develop ⊇ main——否则下次 develop→main
  里程碑会因「两侧同文件各自演进」产生冲突（#293 教训）。**自动化（`main-develop-sync.yml`）**：push main →
  比较两分支内容，main 确有领先内容 → 自动开反向 PR（head=main base=develop）+ enable 原生 auto-merge
  （squash，CI 绿自动合）；内容一致（里程碑后常态）→ 自动跳过 **并清理遗留的同步 PR（撤 auto-merge + 关闭 + 删分支）**；
  冲突 → 不开 auto-merge 留人工。
  **workflow 侧实现陷阱（2026-09-13 实测）**：`main-develop-sync.yml` 里解析预检结果的 `case "$verdict"` 中
  `manual|*)` 自带 `*` 兜底，**必须排在 `ok)` 之后**——排在前面时 `VERDICT=ok` 永远落进兜底（预检通过、退出码 0
  却 `exit 1`，同步 PR 建不出来，main 独有提交同步不回 develop）。改该 case 块时保持 `skip → ok → 兜底` 顺序。
  **合并前预检（2026-09-13 加固，`scripts/sync-preflight.sh`）**：推送/enable auto-merge 之前必须通过
  —— `VERDICT=skip`（空转，树相同）→ 不建 PR 且清理陈旧 PR；`manual`（合并预演冲突 / 会删除 develop 内容）
  → 撤 auto-merge + 留言人工；`ok` → 才自动合。背景：#467 曾留下一个「空转但仍开着 auto-merge」的同步 PR
  （里程碑已把内容带回 develop），需人工发现后关闭。
  人工兜底步骤（自动化不可用时手动执行）：
  ① `git fetch origin --prune`（先刷新全部引用，勿在陈旧 tracking 上判断）；
  ② `git diff origin/main origin/develop --stat` 确认 main 确有领先内容；
  ③ `gh pr create --base develop --head main --title "chore(sync): main → develop 同步"`；
  ④ CI（build + folia-smoke）绿后 `gh pr merge <编号> --squash`（不用 auto-merge，仅里程碑 develop→main 用）。
  重复合并不冲突：即使内容先直合 main、又经里程碑从 develop 带回，git 对两侧相同新增视为干净合并。
  **冲突人工判定清单（B，#314 教训）**：sync PR 报 CONFLICTING/DIRTY 时按序判定，勿直接改代码：
  ① `git fetch origin --prune`；
  ② `git diff origin/main origin/develop --stat`——**空 = 两分支内容一致**（里程碑 squash 后常态），PR 无可同步内容，关闭即可；
  ③ 本地实测三方合并：`git merge-tree $(git merge-base origin/main origin/develop) origin/main origin/develop`
     输出 0 冲突 = GitHub 历史拓扑误报（里程碑 squash 使两侧相对旧 base 各自演进），内容一致即可安全关闭；
  ④ 确有真实冲突 → 取 develop 优先人工合并（#293/#301 教训：先并 main 独有内容，再人工解冲突）。
- **正式发版（完整流程，2026-10-05 1.0.29 实战固化，详见 docs/publishing-platforms.md §5.6）**：
  0. **发布流水线的手动兜底**：`publish.yml` 支持 `workflow_dispatch`（默认 `dry_run=true` 只跑 check+构建，
     不发布）。tag 触发被 `paths-ignore` 吞掉或中途失败时用它重跑：
     `gh workflow run publish.yml --ref <tag|main> -f dry_run=false`（`--ref <tag>` 走 release，`--ref main` 走 beta）。
     ⚠️ 始终先用默认的 `dry_run=true` 跑一次确认产物正常。
  1. **CHANGELOG 归拢**（发布前）：`[Unreleased]` 节改名 `[<version>] - <date>`，并补齐里程碑内各 PR 缺失条目
     （1.0.29 时 #523/#524/#525 曾漏记）——纯文档 PR 合 main（CHANGELOG.md 在 paths-ignore，不触发发布）。
  2. **打 tag 发布**：`git tag <version> origin/main`（轻量、纯 SemVer、不加 `v`）→ `git push origin <version>`
     → 触发 publish.yml：完整 `./gradlew check` → Hangar/Modrinth release → GitHub Release → 版本自增 bump。
  3. **版本自增**（自动化）：publish 末尾开 `bump-version/<next>` PR，CI 绿 auto-merge 合 main → 版本推进 <next>。
  4. **bump 父仓库指针**（发布完成后，手动）：插件是父仓库 `OrzMC/OrzMC` 的 submodule（path=plugin, branch=main）——
     `git -C plugin checkout main && git -C plugin reset --hard origin/main` 对齐发布后 main，再到父仓库
     `git add plugin && git commit -m "chore(submodule): bump plugin 指针到 main 最新（<v> 正式版已发布 + 版本推进 <next>）"`
     + `git push origin main`（父仓库 main 会打印 `Changes must be made through a pull request`，owner 有 bypass 可推入）。
  5. **切回 develop**：`git -C plugin checkout develop && git fetch origin --prune && git reset --hard origin/develop`。

**门禁（GitHub 强制）**：main 与 develop 各有 ruleset = PR 必合 + 必选检查 build/folia-smoke/e2e-paper/e2e-lp/e2e-im/e2e-player/codecov-patch +
禁强推/删除；默认分支 = develop；仓库 Allow auto-merge 已开。
**夜间质量闭环**（`.github/workflows/nightly.yml`，每日 01:30）：`check` + 双核心自举 E2E + builtin 变体；
失败自动开 issue（`nightly-failure` 标签去重）、恢复后自动关闭——回归发现入口，不要绕过它直接改代码。

**自建 PR 审批自动化（`approval-gate`）**：owner 自建 PR 无法自审（GitHub 硬限制），且仓库仅 1 个协作者，
故“外部 PR 需评审”改由必需检查 `approval-gate` 承载：**可信作者（owner / dependabot / github-actions）
直接通过**，其他作者必须 `reviewDecision == APPROVED` 才通过；原生 `required_approving_review_count`
已关闭（`enforce_admins` 也置 false，保留 `--admin` 紧急逃生口）。因此自建与 dependabot PR
**CI 绿即可自动合并**（`gh pr merge <n> --squash --auto --delete-branch`），外部真人 PR 仍需评审。
机制、配套 ruleset 设置与回滚步骤见 [`docs/dev/repo-automation.md`](docs/dev/repo-automation.md)。

**依赖安全告警（Dependabot）**：`Dependabot Updates` 作业曾每天红一片——依赖图里残留了 2026-01-09
已删除的 `pom.xml` manifest（仓库早已改用 Gradle），security update 必然 `pom.xml not found`。
7 条告警已于 2026-10-22 按「残留 manifest / 测试套件传递依赖」两类处置（0 open）；
新增告警先看 `dependency.manifest_path` 是否还在默认分支，处置结论与复核条件见
[`docs/dev/dependency-security-alerts.md`](docs/dev/dependency-security-alerts.md)。
**依赖 PR 的收敛策略（2026-11-09）**：同生态 minor/patch 合成一个分组 PR（`*-minor-patch`），
`cooldown` 7 天（Gradle 额外 major 14 天——`github-actions` 只认 `default-days`，`semver-*-days` 写上去会让整份配置非法、Dependabot 静默停更）；
major 逐个单列、security 单独分组——这两类**留人工**。
低风险分组 PR 由 `dependabot-merge.yml` 在 CI 全绿后自动 squash 合并（详见 `docs/dev/repo-automation.md` §5.1）。
改分组命名必须同步改该 workflow 的标题匹配，否则自动合并会静默停止。

**铁律**

- 禁止直接 push main/develop；一切改动经 PR（squash 合并）。
- **未提交改动严禁跨分支操作；先落地再动分支**（#315/#316 三次吞改动教训——改完未 commit 就 checkout/reset，
  工作区被 reset --hard 静默清掉；根因是旧版「动分支前先 reset 基线」诱导了危险多步操作）：
  1. 每完成一处修改并验证绿后**立即 commit 到当前分支**（哪怕没想好开 PR）；绝不带着未提交改动跨命令。
  2. 开新 PR 分支**严禁**先切基线再 reset——直接一步完成（天然不碰工作区）：
     `git fetch origin --prune && git checkout -b <分支> origin/<基线>`
  3. `git reset --hard` 仅用于强制对齐本地基线分支，且执行前强制检查工作区干净：
     `git status --porcelain | grep . && echo "⚠️ 工作区有改动，禁止 reset（先 commit/stash）"`（有输出即停）。
  4. 工作区已有改动又必须切分支时：`git stash push -u` → 切 → `git stash pop`；**禁止 reset 丢弃**。
  5. 任何分支操作后核验 `git diff origin/<基线> --stat` 确认改动完整（#315 曾靠二次确认发现改动被吞）。
- 防止脏工作区把错误内容带进 PR（#286/#290 教训：错误树被 squash 合入 remote）：PR 分支基于
  `origin/<基线>` 干净拉出（上条 2），合入前核验 `git diff origin/<基线>`。
- **合并后收尾惯例（C）**：PR squash 合并后立即：① 删本地分支（`git branch -D <分支>`）；②
  `git fetch origin --prune`（清理远端已删分支的 tracking 引用——refspec 修复前 stale 引用会残留并引发
  force-with-lease 误拒）；③ 本地基线分支同步 `git checkout <基线> && git reset --hard origin/<基线>`
  （执行前先跑守卫 `git status --porcelain | grep .`，有输出即停——见「未提交改动严禁跨分支操作」第 3 条）；④ 顺手清理孤儿实验分支（无 PR 关联的 `ci/*`/`fix/*` 历史分支可删）。
- beta 只对应「验收过的功能集」；纯文档/CI/流程改动合 main 不发版，无需为「怕发版」而卡文档 PR。

## 多 AI Agent 协作约定（不同厂商工具交叉使用）

本仓库支持 Claude Code / Codex / Gemini CLI / Cursor / Cline 等**任意厂商 AI agent 工具**协作迭代。共同遵守：

1. **单一事实源**：所有仓库指引只维护本文件（AGENTS.md）。`CLAUDE.md` / `GEMINI.md` / `.cursor/rules/` 是桥接入口，内容一律引用本文件。修改指引只改 AGENTS.md；详细案例写 `docs/dev/` 并被本文件引用。
2. **动手前必读**：任何 agent 在改代码前，先读 AGENTS.md（自动加载）+ 涉及模块的 `docs/` 文档；不熟悉 Folia 线程/LP 集成必须先读 `docs/dev/folia-luckperms-gotchas.md`。
3. **开发流程**（仓库级规范，所有 agent 遵守）：
   - **分支与提交流程**：完整规范见「开发工作流与发布」一节。要点：日常分支一律从 `origin/develop` 拉出
     （`feature/<主题>` / `fix/<主题>`），PR 目标 base=`develop`，squash 合并，**禁止直接 push `main`/`develop`**；
     纯文档/CI 改动**默认也走 develop**（E：直合 main 会触发 main→develop 反向同步空转 PR，
     #314 误报冲突教训；publish 对纯文档路径跳过发布故不发版，随下次里程碑并 main 即可）；
     仅 owner 特批的紧急文档（如 AGENTS 流程修正需立即生效、README 修复线上指引）可直接 PR 合 main；
   - CI 门禁：PR 必须 CI 绿（`./gradlew check`：spotless + test + integrationTest + shadowJar；
     PR→develop 与 PR→main 同样要求）；
   - 本地提交前：`./gradlew spotlessApply && ./gradlew test` 全绿。
   - 提交信息遵循仓库现有风格（conventional commits，如 `fix(folia): ...` / `feat(portal): ...` / `docs: ...`），中文描述。
   - 合并规范：squash merge；PR 落后 base 先 rebase + force push。
4. **多工具分工建议**（可按需组合，无强制）：
   - 实现/重构：任一工具均可（Claude Code / Codex / Gemini CLI）
   - 代码审查：建议换一个工具做（不同厂商模型视角互补），审查输出记录到 PR 评论区
   - 测试补齐：可并行给另一个 agent（如 Cursor 补测试用例）
   - 接力原则：上一棒把上下文写进 PR 描述/提交信息/任务文件（如 `/tmp/task.md`），下一棒以「验证 + 完成剩余」为主，**不要重写已确认的代码**
5. **文档纪律**：
   - 文档总索引在 `docs/README.md`（按读者角色组织）；改文档前先看目标文档头部「状态：现行/归档」与「最后更新」。
   - 行为/配置/权限变更必须同步文档（README、docs/、`docs/features.md` 玩家指南等），与代码同 PR。
   - 新增实战教训（踩坑）沉淀到 `docs/dev/` 并同步本文件红线；本文件只放精炼红线，细节进 docs。
   - CHANGELOG.md 按仓库惯例更新。
6. **测试服验证**：涉及事件/通知/审核流程的改动，按 `docs/dev/folia-luckperms-gotchas.md` §6 在 Folia 测试服真机验证后再合并。

## AI 迭代成本控制（2026-08-26 首版 / 09-04 增补，必读）

大 PR / 多轮评审 / 长会话的 token 消耗会指数增长：整文件读进上下文后**后续每个回合都重复计费**；一轮全量 code review、一次全量 1371 用例测试都是几十万 token。任何 agent 在长迭代中都遵守以下红线，避免项目维护成本爆炸：

1. **评审分级，默认少评**：改动 < 100 行用 `git diff` 本地自查即可；大改动先明确「审查范围 + 维度」（如只审安全/并发）再派评审；全量 code review 默认 ≤ 2 轮，每轮开始前先问需求方「是否继续」。换厂商 agent 交叉评审只用于安全/线程/资金相关高风险改动。
2. **需求一次给齐**：偏好/默认值/边界（如「默认 fail-close、告警不刷屏」）必须在动手前确认。「先做后改」= 已做工作推倒重验，成本翻倍——默认不做，除非需求方明确要求探索式开发。
3. **测试分层**：中途只跑受影响测试类（`./gradlew test --tests <类名>`）；`spotlessApply && test` 全量只在提交前跑一次。每轮全量跑一遍与改动无关的用例是纯浪费。
4. **上下文瘦身**：不整文件读进主对话——`grep` 定位 + 片段读取；大范围扫描派 Explore/子代理只回结论，不把文件灌进主上下文。读进上下文的内容在后续每个回合重复计费，是最隐蔽的成本来源。
5. **大 PR 拆小**：单 PR 增删目标 < ~500 行；同一主题拆多个顺序小 PR，评审面小成本小，也便于合并与回滚。
6. **合并授权前置**：需求方在开始时说清「修完即合 / 每轮确认 / 等 CI」，agent 不再每步往返确认。
7. **成本透明 + 可喊停**：长会话/多轮评审中 agent 每轮主动报累计规模；需求方随时可喊「直接合」，agent 应立即停止迭代只做收尾（合并 PR #226 时用户中途喊停即正确干预）。
8. **长任务分轮 + 交接文件**：大工程（跨周工作量）先拆成**自包含卡**（每卡：目标文件 / 改动点 / 验收 / 引用文档编号），卡规格写进交接文件（本机稳定路径，如 `~/im-gateway-handoff.md`）；每轮 2–3 卡一个汇报停点；换会话 / 上下文压缩后凭交接文件直接续作，**不回读旧对话**（2026-09-04 IM 网关工程验证有效）。
9. **token 预警即压缩或新开会话**：长会话中感知 token 成本高（或需求方提示），立即收尾当前卡并写 / 更新交接文件；**独立性强的任务直接新开会话**执行——新会话以「读交接文件 X + 从卡 Y 开始」开场，不靠长会话一路硬跑；压缩后旧细节一律从交接文件 / 文档 / git 取，禁止凭记忆复述。
10. **实施前对齐接口草图**：跨多文件或协议类代码任务（新类 / 新包 / 网络协议），先输出「文件清单 + 关键签名 + 数据流」让需求方确认一次再落码——返工重写 = 已消耗 token 全浪费（IM 网关 S1/S2 的 mock 范式、API 设计先行即为此）。
11. **阶段汇报用引用不重复**：汇报进度 / 结论引文件路径、PR 号、提交号，不复述旧内容；表格与短句优先（冗长输出按 token 重复计费）。
12. **多 PR 批轮询等 CI**：多个 PR 并行等 CI 时，一次长 sleep（~2.5min）后批量 `gh pr checks`，不逐 PR 高频空转轮询。
13. **环境事实入库**：本仓库多模块 gradle 用 `:test --tests <类>`（根任务 `test` 会连带 orzmc-api 无匹配失败）、文档纪律、常用路径等一次性写入 AGENTS / 交接文件，避免各会话重复考古发现。
14. **长时任务连续执行（2026-09-16 增补）**：需求方授权「CI 绿后合入即继续，直到完成全部」的长跑任务（如 i18n 逐域迁移），agent **无需逐轮确认**：每域/每卡一个独立小 PR → CI 绿即 squash 合入 develop → 基于最新 develop 开下一卡。纪律：
    - **顺序链合入防冲突**：多个 PR 若改动同一批文件（如语言包 / MessageKeys 等尾部追加文件），必须**串行链式**合入（每 PR 基于最新 develop 拉分支），禁止并行攒批后统一合——文件尾 hunk 会冲突，rebase 往返更贵；
    - **轮次预算与收口**：每轮（单回合）默认产出 1–2 个功能 PR；到预算或上下文变长（token 成本信号）即**收口**——不新开卡，只提交/开 PR/等 CI 绿合入 + 更新交接文档 + 阶段汇报，然后停下等下一轮指令；
    - **批量轮询**：串行等 CI 用一次 sleep ~2.5min 后批量 `gh pr checks`（多 PR 并行时同规则），不许逐 PR 高频空转。
15. **交接文档 + 上下文压缩（2026-09-16 增补，跨会话/压缩续作单一事实源）**：长任务开跑即建交接文件并保持最新；上下文压缩或换会话后**一律凭交接文件续作，不回读旧对话、不凭记忆复述**（旧细节只从交接/文档/git 取）。交接文档位置：仓库内 `docs/dev/<task>-handoff.md`（随 PR 可见，推荐）或本机 `~/<task>-handoff.md`（涉密/不随仓库）；第一版交接声明所用位置。模板（必备块）：
```markdown
# <任务> 交接
> 状态：现行 ｜ 最后更新：YYYY-MM-DD
## 任务与目标
一句话 + 完成验收定义（引用方案文档编号/PR）。
## 已完成（按时间倒序）
- PR #xxx 描述结果；PR #yyy …
## 进行中卡
- 分支：feature/<名>（基 origin/develop）
- 改动范围 / 已完成步骤 / 下一步动作
- 风险：如「语言包尾部追加，PR 必须串行合入」
## 未完成清单（按依赖排序）
## 下一棒开场指令
「读 <交接路径>，从卡 X 开始：checkout 分支 <名>，完成 Y，验收 Z；`spotlessApply && :test --tests …`；CI 绿合入后继续卡 X+1」
```

## 完整案例与修复时间线

详见 `docs/dev/folia-luckperms-gotchas.md`（Folia/LP 红线根因分析、正确异步模式、f0fbe1b/8000f2f/bf2f588 三阶段修复教训、测试服验证方法论）。
