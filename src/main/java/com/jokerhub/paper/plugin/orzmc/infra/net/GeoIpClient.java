package com.jokerhub.paper.plugin.orzmc.infra.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * 国家码查询客户端（多 provider 兜底，2026-11 针对 #538「GeoIP 解析不可靠」重构）。
 *
 * <p><b>为什么要多源</b>：原实现只打一个第三方（{@code get.geojs.io}），该源超时/限流/下线时
 * 每次登录都会走「解析失败」分支——默认 fail-close 下就是<b>把正常玩家踢掉</b>
 * （线上实测：同一玩家 14:24 被拒、14:25 重试才进来）。现在按配置顺序依次尝试，
 * 首个拿到非空国家码的 provider 胜出，单源故障不再直接导致登录失败。</p>
 *
 * <p><b>时间预算</b>：passive 链路有硬上限——登录决策只等 {@code GeoIpAccessService.DECISION_TIMEOUT_MS}
 * （5s）。因此本类在<b>总预算</b>内依次尝试（每个 provider 另有单次上限，且自动收缩到剩余预算），
 * 预算耗尽立即失败，绝不让「多试几家」把决策窗口撑爆（撑爆= 玩家被 fail-close 踢掉，等于没修）。</p>
 *
 * <p><b>单源预算必须真的是「单源」的</b>（2026-12 线上事故）：如果只把超时交给
 * {@code AsyncHttp}，它的外层看门狗会额外加 ~1s 余量——主源卡住就会吃掉几乎整个预算，
 * 兜底源只剩几百毫秒，多源兜底形同不存在。因此这里对每次尝试加了一层<b>硬上限</b>
 * （{@code orTimeout}），保证「主源失败 → 兜底源拿到完整预算」。</p>
 *
 * <p><b>简易熔断</b>：同一源连续失败 {@value #FAILURES_TO_DEPRIORITIZE} 次后，在
 * {@link #DEPRIORITIZE_WINDOW} 内被排到链尾（仍可尝试，只是不再占链头吃预算）。</p>
 *
 * <p><b>可观测</b>：结果里带命中来源（{@link GeoIpResult#provider()}）；全部失败时抛
 * {@link LookupException} 并携带逐条尝试原因，调用方可一次性告警/落日志，
 * 不必再猜「是超时还是限流还是空响应」。</p>
 *
 * <p><b>隐私/安全</b>：仅查询国家码，不使用其余字段；不记录完整响应到玩家可见位置。</p>
 */
public final class GeoIpClient {

    /**
     * 默认 provider 链：**按 2026-12 线上实测排序**（在生产主机容器内用插件同参数 40 次<b>冷连接</b>采样，
     * 同一出口、同一时刻）。
     *
     * <table>
     *   <tr><th>源</th><th>成功率</th><th>冷连接 p50 / p95 / max</th><th>备注</th></tr>
     *   <tr><td>{@code geojs}</td><td>40/40</td><td>614 / 645 / 1003 ms</td><td>官方标注无速率限制——<b>首选</b></td></tr>
     *   <tr><td>{@code countryis}</td><td>40/40</td><td>706 / 735 / 1040 ms</td><td>明确允许商业使用、无配额、可自托管；但
     *       Cloudflare/Quad9 等 anycast 段会直接返 <b>404</b>（白吃一个预算槽）→ 次选</td></tr>
     *   <tr><td>{@code ipwhois}</td><td>36/40</td><td>757 / 1290 / 1328 ms</td><td>实测 4 次
     *       {@code HttpConnectTimeoutException}（≈2s 打满），且免费额度有限 → <b>不进默认链</b></td></tr>
     * </table>
     *
     * <p>两家成功率一样时，把<b>延迟更低且不会返 404</b> 的放前面：主源命中率高了，冷连接总耗时
     * 和失败面都小。需要 {@code country.is} 的商业条款/自托管能力时，在 {@code geoip.providers}
     * 里写成 {@code [countryis, geojs]} 即可。</p>
     */
    public static final List<Provider> DEFAULT_PROVIDERS = List.of(Provider.GEOJS, Provider.COUNTRY_IS);

    /**
     * 单 provider 默认超时。
     *
     * <p><b>2026-12 修正（线上事故：解析失败把玩家踢掉）</b>：原值 1.2s 是「每源真实上限」的假设，
     * 但实测一次<b>冷连接</b>（低频登录必然冷）的 DNS + TCP + TLS + 响应要 0.7~1.0s，1.2s 只剩毫厘余量。
     * 现改为 2s：决策窗同步抬到 5s（{@code GeoIpAccessService.DECISION_TIMEOUT_MS}），
     * 主源打满后兜底源仍有约 2.4s 可用预算。</p>
     */
    public static final Duration DEFAULT_PER_PROVIDER_TIMEOUT = Duration.ofMillis(2000);

    /** 单次尝试的最短有意义预算；剩余不足时直接放弃后续 provider（省一次注定超时的请求）。 */
    static final long MIN_ATTEMPT_BUDGET_MS = 250L;

    /**
     * 单源<b>硬上限</b>相对配置超时的余量（毫秒）。
     *
     * <p>硬上限（{@link CompletableFuture#orTimeout}）是兜底，不是主路径：留这点余量让 JDK 自己的
     * {@code HttpConnectTimeoutException} / {@code HttpTimeoutException} 先触发，日志才分得清
     * 「连不上」和「连上没响应」。真正的用途是 JDK 超时<b>覆盖不到</b>的场景——DNS 解析卡死
     * （JDK 的 connectTimeout / request timeout 都不含地址解析）。</p>
     */
    static final long HARD_CAP_SLACK_MS = 150L;

    /** 连续失败达到该次数后，该源在 {@link #DEPRIORITIZE_WINDOW} 内被排到链尾（简易熔断）。 */
    static final int FAILURES_TO_DEPRIORITIZE = 2;

    /** 熔断窗口：持续劣化的源降级这么久，避免每次登录都先白等它一个完整预算。 */
    static final Duration DEPRIORITIZE_WINDOW = Duration.ofMinutes(1);

    /**
     * 查询结果。
     *
     * @param countryCode ISO 3166-1 alpha-2（大写；无法定位时为空串）
     * @param rawJson 命中的原始响应（仅供日志/排查，含第三方字段）
     * @param provider 命中的 provider 标识（{@code geojs}/{@code countryis}/{@code ipwhois}）
     */
    public record GeoIpResult(String countryCode, String rawJson, String provider) {
        /** 兼容旧调用（provider 未知）。 */
        public GeoIpResult(String countryCode, String rawJson) {
            this(countryCode, rawJson, "unknown");
        }

        public GeoIpResult {
            countryCode = countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT);
        }
    }

    /** 支持的第三方源；{@code id} 是配置里可写的名字。 */
    public enum Provider {
        /** get.geojs.io（字段 {@code country_code}；免费、官方标注无速率限制）。 */
        GEOJS("geojs", "https://get.geojs.io/v1/ip/geo/%s.json", "country_code"),
        /** api.country.is（字段 {@code country}；免费、无配额、允许商业使用、开源可自托管）。 */
        COUNTRY_IS("countryis", "https://api.country.is/%s", "country"),
        /** ipwho.is（字段 {@code country_code}；免费额度有限 + 商业条款需自查，默认不启用）。 */
        IPWHOIS("ipwhois", "https://ipwho.is/%s", "country_code");

        private final String id;
        private final String urlTemplate;
        private final String countryField;

        Provider(String id, String urlTemplate, String countryField) {
            this.id = id;
            this.urlTemplate = urlTemplate;
            this.countryField = countryField;
        }

        public String id() {
            return id;
        }

        String url(String ipAddress) {
            return String.format(urlTemplate, ipAddress);
        }

        /**
         * 从响应体解析国家码（解析失败/字段缺失/显式失败标记 → 空串，由调用方当作「本次尝试失败」）。
         *
         * <p>{@code ipwho.is} 会以 HTTP 200 + {@code success:false} 表达失败（如保留段），
         * 必须显式判掉，否则会被当成「无国家码」而误记为成功响应。</p>
         */
        String extractCountryCode(String body) {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            if (json.has("success") && !json.get("success").getAsBoolean()) {
                return "";
            }
            if (!json.has(countryField) || json.get(countryField).isJsonNull()) {
                return "";
            }
            return json.get(countryField).getAsString();
        }

        /** 配置名 → provider（大小写不敏感）；未知返回 {@code null}。 */
        public static Provider parse(String name) {
            if (name == null) {
                return null;
            }
            String want = name.trim().toLowerCase(Locale.ROOT);
            for (Provider p : values()) {
                if (p.id.equals(want)) {
                    return p;
                }
            }
            return null;
        }
    }

    /** 全部 provider 都失败（含预算耗尽）。{@link #attempts()} 记录逐条原因，便于一次性告警。 */
    public static final class LookupException extends RuntimeException {
        private final List<String> attempts;

        LookupException(String ipAddress, List<String> attempts) {
            super("GeoIP 查询失败 " + ipAddress + "（" + String.join("; ", attempts) + "）");
            this.attempts = List.copyOf(attempts);
        }

        public List<String> attempts() {
            return attempts;
        }
    }

    /**
     * 单源取数接口（测试可注入）。生产实现打第三方 HTTPS；测试桩可以返回「永不完成」的 future，
     * 因为硬上限/熔断的判定发生在异步回调里（Mockito 的静态桩只在发起线程有效，接不住这种用例）。
     */
    @FunctionalInterface
    interface Fetcher {
        CompletableFuture<GeoIpResult> fetch(Provider provider, String ipAddress, Duration timeout);
    }

    private final Duration perProviderTimeout;
    private final Fetcher fetcher;

    /** 各源的连续失败次数与熔断到期时刻（{@code ConcurrentHashMap}：多 netty 线程并发登录）。 */
    private final ConcurrentMap<Provider, Health> health = new ConcurrentHashMap<>();

    /** 单源健康状态：连续失败计数 + 熔断到期时刻（毫秒时间戳，0 = 未熔断）。 */
    private record Health(int consecutiveFailures, long deprioritizedUntilMillis) {}

    public GeoIpClient() {
        this(DEFAULT_PER_PROVIDER_TIMEOUT, GeoIpClient::httpFetch);
    }

    public GeoIpClient(Duration perProviderTimeout) {
        this(perProviderTimeout, GeoIpClient::httpFetch);
    }

    GeoIpClient(Duration perProviderTimeout, Fetcher fetcher) {
        this.perProviderTimeout = perProviderTimeout == null ? DEFAULT_PER_PROVIDER_TIMEOUT : perProviderTimeout;
        this.fetcher = fetcher == null ? GeoIpClient::httpFetch : fetcher;
    }

    /** 默认链 + 默认单次超时（通用预算见 {@link #lookup(String, List, Duration, Duration)}）。 */
    public CompletableFuture<GeoIpResult> lookup(String ipAddress) {
        return lookup(ipAddress, DEFAULT_PROVIDERS, perProviderTimeout, Duration.ofSeconds(5));
    }

    /**
     * 按顺序尝试 provider，首个拿到非空国家码者返回。
     *
     * @param providers 已解析的 provider 链（空 → 视为配置错误，直接失败）
     * @param perProviderTimeoutMs 单个 provider 的超时上限（毫秒，{@code <=0} → 用默认）
     * @param totalBudget 总预算（必须小于登录决策窗口；预算耗尽立即失败）
     */
    public CompletableFuture<GeoIpResult> lookup(
            String ipAddress, List<Provider> providers, Duration perProviderTimeoutMs, Duration totalBudget) {
        if (ipAddress == null || ipAddress.isBlank()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("ipAddress must not be blank"));
        }
        List<Provider> chain = providers == null ? List.of() : List.copyOf(providers);
        Duration perProvider =
                (perProviderTimeoutMs == null || perProviderTimeoutMs.isZero() || perProviderTimeoutMs.isNegative())
                        ? perProviderTimeout
                        : perProviderTimeoutMs;
        long budgetMs = Math.max(0L, totalBudget == null ? 5000L : totalBudget.toMillis());
        long deadline = System.nanoTime() + Duration.ofMillis(budgetMs).toNanos();
        return attempt(ipAddress, orderByHealth(chain), 0, perProvider, deadline, new ArrayList<>());
    }

    /**
     * 按健康度排序：熔断中的源排到链尾（仍可被尝试，只是不再占着链头吃预算）。
     *
     * <p>2026-12 事故根因之一：主源持续劣化时，严格按配置顺序串行尝试会让每次登录都先白等一个
     * 完整单源预算，兜底源只剩个零头——「多源兜底」在数学上没有机会。</p>
     */
    private List<Provider> orderByHealth(List<Provider> chain) {
        if (chain.size() < 2) {
            return chain;
        }
        long now = System.currentTimeMillis();
        List<Provider> healthy = new ArrayList<>(chain.size());
        List<Provider> degraded = new ArrayList<>();
        for (Provider provider : chain) {
            Health state = health.get(provider);
            boolean open = state != null && state.deprioritizedUntilMillis() > now;
            (open ? degraded : healthy).add(provider);
        }
        if (degraded.isEmpty()) {
            return chain;
        }
        healthy.addAll(degraded);
        return List.copyOf(healthy);
    }

    /** 记录一次成功（复位熔断计数）。 */
    private void markSuccess(Provider provider) {
        health.remove(provider);
    }

    /** 记录一次失败；连续失败达到阈值后熔断一段时间（排到链尾）。 */
    private void markFailure(Provider provider) {
        health.compute(provider, (key, state) -> {
            int failures = (state == null ? 0 : state.consecutiveFailures()) + 1;
            long openUntil = failures >= FAILURES_TO_DEPRIORITIZE
                    ? System.currentTimeMillis() + DEPRIORITIZE_WINDOW.toMillis()
                    : 0L;
            return new Health(failures, openUntil);
        });
    }

    /**
     * 依次尝试（递归 + {@code thenCompose}，不阻塞任何线程）。
     *
     * @param attempts 逐条失败原因（同步收集；链是串行推进的，无并发写）
     */
    private CompletableFuture<GeoIpResult> attempt(
            String ipAddress,
            List<Provider> chain,
            int index,
            Duration perProviderTimeout,
            long deadlineNanos,
            List<String> attempts) {
        if (index >= chain.size()) {
            return CompletableFuture.failedFuture(new LookupException(ipAddress, attempts));
        }
        long remainingMs = (deadlineNanos - System.nanoTime()) / 1_000_000L;
        Provider provider = chain.get(index);
        if (remainingMs < MIN_ATTEMPT_BUDGET_MS) {
            attempts.add(provider.id() + ": budget exhausted（剩余 " + Math.max(0, remainingMs) + "ms）");
            return CompletableFuture.failedFuture(new LookupException(ipAddress, attempts));
        }
        long timeoutMs = Math.min(perProviderTimeout.toMillis(), remainingMs);
        // 硬上限：JDK 的超时不含 DNS 解析，卡死的解析只能靠这一层兜住；同时保证「单源耗时」
        // 真的等于配置值（否则 AsyncHttp 看门狗的 +1s 余量会把兜底源的预算吃光，2026-12 事故）。
        long capMs = hardCapMs(timeoutMs, remainingMs);
        CompletableFuture<GeoIpResult> raw = fetch(provider, ipAddress, Duration.ofMillis(timeoutMs));
        return raw.orTimeout(capMs, TimeUnit.MILLISECONDS)
                .handle((result, ex) -> {
                    if (ex == null && result != null && !result.countryCode().isBlank()) {
                        markSuccess(provider);
                        return CompletableFuture.completedFuture(result);
                    }
                    if (ex != null) {
                        raw.cancel(true); // 硬上限命中后释放底层连接，别让它继续占着
                        // 只有「真异常/超时」才计入熔断：空国家码是「这个源库里没这段数据」（保留段/云段），
                        // 不是源不健康——把它算进熔断会让健康源被数据空洞打成劣化（2026-12 审查发现）。
                        markFailure(provider);
                    }
                    attempts.add(
                            provider.id() + ": " + (ex != null ? describeFailure(ex, capMs) : "空国家码（该源无此段数据，不计熔断）"));
                    return attempt(ipAddress, chain, index + 1, perProviderTimeout, deadlineNanos, attempts);
                })
                .thenCompose(cf -> cf);
    }

    /**
     * 单次尝试的硬上限（毫秒）：单源超时 + 小余量，且不越剩余预算。
     *
     * <p>余量是为了让 JDK 自己的阶段化超时（连不上 / 连上没响应）先触发，保留可观测性。</p>
     */
    static long hardCapMs(long timeoutMs, long remainingMs) {
        return Math.max(timeoutMs, Math.min(timeoutMs + HARD_CAP_SLACK_MS, remainingMs));
    }

    /** 单次尝试的失败描述：硬上限超时单独措辞（多半是 DNS/连接建立卡死，不是对端慢）。 */
    private static String describeFailure(Throwable ex, long hardCapMs) {
        Throwable root = unwrap(ex);
        if (root instanceof java.util.concurrent.TimeoutException
                && (root.getMessage() == null || root.getMessage().isBlank())) {
            return "timeout(" + hardCapMs + "ms 单源硬上限：DNS 或连接建立卡死)";
        }
        return rootMessage(root);
    }

    /** 剥掉 CompletionException / ExecutionException 外壳。 */
    private static Throwable unwrap(Throwable ex) {
        Throwable cur = ex;
        while ((cur instanceof CompletionException || cur instanceof java.util.concurrent.ExecutionException)
                && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur;
    }

    private CompletableFuture<GeoIpResult> fetch(Provider provider, String ipAddress, Duration timeout) {
        return fetcher.fetch(provider, ipAddress, timeout);
    }

    /** 生产实现：打第三方 HTTPS，取国家码字段。 */
    private static CompletableFuture<GeoIpResult> httpFetch(Provider provider, String ipAddress, Duration timeout) {
        return AsyncHttp.get(provider.url(ipAddress), Map.of(), timeout, timeout, 0)
                .thenApply(resp -> {
                    if (resp == null) {
                        throw new IllegalStateException("空响应");
                    }
                    int status = resp.statusCode();
                    String body = resp.body() == null ? "" : resp.body();
                    if (status < 200 || status >= 300) {
                        throw new IllegalStateException("HTTP " + status);
                    }
                    return new GeoIpResult(provider.extractCountryCode(body), body, provider.id());
                });
    }

    /** 把链式异常压成一行可读原因（超时/连接失败/解析失败都是这里的常见值）。 */
    private static String rootMessage(Throwable ex) {
        Throwable cur = unwrap(ex);
        String type = cur.getClass().getSimpleName();
        String message = cur.getMessage();
        return (message == null || message.isBlank()) ? type : type + "(" + clip(message) + ")";
    }

    private static String clip(String s) {
        return s.length() <= 120 ? s : s.substring(0, 120) + "…";
    }

    /**
     * 解析配置里的 provider 名字列表（未知名字忽略，去重保序）。
     *
     * <p>返回空列表时调用方应回退到 {@link #DEFAULT_PROVIDERS}——配置写错不应把地区限制彻底废掉。</p>
     */
    public static List<Provider> parseProviders(Iterable<String> names) {
        if (names == null) {
            return List.of();
        }
        LinkedHashSet<Provider> out = new LinkedHashSet<>();
        for (String name : names) {
            Provider p = Provider.parse(name);
            if (p != null) {
                out.add(p);
            }
        }
        return List.copyOf(out);
    }

    /** 供校验提示用：合法 provider 名清单。 */
    public static List<String> providerIds() {
        return java.util.Arrays.stream(Provider.values())
                .map(Provider::id)
                .filter(Objects::nonNull)
                .toList();
    }
}
