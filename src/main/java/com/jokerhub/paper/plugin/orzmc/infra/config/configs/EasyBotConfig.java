package com.jokerhub.paper.plugin.orzmc.infra.config.configs;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

/**
 * EasyBot IM Gateway 类型化配置。
 *
 * <p>支持多平台消息路由：每个平台独立配置 admin_group / player_group / admin_dm。</p>
 */
public record EasyBotConfig(
        String apiServer,
        String wsServer,
        String apiKey,
        Map<String, PlatformEntry> platforms,
        int httpConnectTimeoutSec,
        int httpRequestTimeoutSec,
        int httpMaxRetries,
        int wsMaxRetries,
        long wsBaseRetryMs,
        long wsMaxDelayMs) {

    public EasyBotConfig {
        apiServer = normalizeBaseUrl(apiServer);
        wsServer = normalizeBaseUrl(wsServer);
        apiKey = clean(apiKey);
        platforms = immutablePlatforms(platforms);
    }

    /**
     * 是否有至少一个平台已启用。
     * 替换了旧的全局 {@code enable_ez_bot} 开关，自动检测平台配置。
     */
    public boolean enabled() {
        return platforms.values().stream().anyMatch(PlatformEntry::enabled);
    }

    /** EasyBot 内置平台（transport）名，用于识别「首段写成了别的平台」这类配置错误。 */
    private static final Set<String> KNOWN_PLATFORMS = Set.of("qq", "telegram", "discord", "feishu", "wechat");

    /** EasyBot bot 实例 id 的长度上限（与网关 {@code MAX_PLATFORM_LENGTH} 一致）。 */
    private static final int MAX_ROUTING_ID_LENGTH = 32;

    /**
     * 是否是合法的 EasyBot bot 实例 id（target 首段）。
     *
     * <p>网关规则见 RFC-0002 §4.1：{@code [A-Za-z0-9_-]{1,32}}，禁 {@code :} / 空白 / 路径分隔符。
     * 单实例部署的默认 bot {@code id == platform}，所以旧配置（{@code qq:chat}）同样合法。</p>
     */
    public static boolean isValidRoutingId(String value) {
        if (value == null || value.isEmpty() || value.length() > MAX_ROUTING_ID_LENGTH) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok =
                    (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /**
     * target 首段是否写成了**别的平台名**（如 {@code platforms.qq.admin_group: 'discord:123'}）。
     *
     * <p>bot id 允许任意 {@code [A-Za-z0-9_-]} 组合，唯独「恰好等于其它平台名」几乎必然是配置错误，
     * 因此只对这一形态提示，不再要求首段必须是本平台名（多机器人下它是 bot id，见 RFC-0002）。</p>
     */
    public static boolean isOtherPlatformName(String segment, String platform) {
        if (segment == null || platform == null) {
            return false;
        }
        String normalized = segment.toLowerCase(Locale.ROOT);
        return KNOWN_PLATFORMS.contains(normalized) && !normalized.equals(platform.toLowerCase(Locale.ROOT));
    }

    /** Values that require a new WebSocket client when changed by config reload. */
    public String connectionFingerprint() {
        return String.join(
                "|",
                apiServer,
                wsServer,
                hashKey(apiKey),
                String.valueOf(httpConnectTimeoutSec),
                String.valueOf(httpRequestTimeoutSec),
                String.valueOf(httpMaxRetries),
                String.valueOf(wsMaxRetries),
                String.valueOf(wsBaseRetryMs),
                String.valueOf(wsMaxDelayMs));
    }

    /**
     * 单个平台配置项。
     *
     * @param enabled     是否启用此平台（false 时不收不发）
     * @param adminGroup  管理群 target（如 "qq:YOUR_GROUP_ID"）
     * @param playerGroup 玩家群 target（为空时 PUBLIC 降级到 adminGroup）
     * @param adminDm     管理员私聊 target（如 "qq:YOUR_USER_ID"）
     */
    public record PlatformEntry(boolean enabled, String adminGroup, String playerGroup, String adminDm) {

        public PlatformEntry {
            adminGroup = clean(adminGroup);
            playerGroup = clean(playerGroup);
            adminDm = clean(adminDm);
        }

        public static PlatformEntry from(ConfigurationSection sec) {
            if (sec == null) {
                return new PlatformEntry(false, "", "", "");
            }
            return new PlatformEntry(
                    sec.getBoolean("enabled", false),
                    sec.getString("admin_group", ""),
                    sec.getString("player_group", ""),
                    sec.getString("admin_dm", ""));
        }
    }

    /**
     * 从 {@code easybot.yml} 的根 {@link ConfigurationSection} 创建配置。
     *
     * @param cfg easybot.yml 的根配置段，null 时返回全默认值（enabled=false）
     * @return EasyBotConfig 实例
     */
    public static EasyBotConfig from(ConfigurationSection cfg) {
        if (cfg == null) {
            return new EasyBotConfig("", "", "", Collections.emptyMap(), 3, 3, 3, 10, 5000, 60000);
        }

        // 解析 platforms 段
        Map<String, PlatformEntry> platforms = Collections.emptyMap();
        ConfigurationSection platformsSec = cfg.getConfigurationSection("platforms");
        if (platformsSec != null) {
            platforms = new LinkedHashMap<>();
            for (String key : platformsSec.getKeys(false)) {
                String normalizedKey = clean(key).toLowerCase(Locale.ROOT);
                if (!normalizedKey.isEmpty()) {
                    platforms.put(normalizedKey, PlatformEntry.from(platformsSec.getConfigurationSection(key)));
                }
            }
        }

        return new EasyBotConfig(
                cfg.getString("api_server", "http://127.0.0.1:8080"),
                cfg.getString("ws_server", "ws://127.0.0.1:8080"),
                cfg.getString("api_key", ""),
                platforms,
                cfg.getInt("http_connect_timeout_seconds", 3),
                cfg.getInt("http_request_timeout_seconds", 3),
                cfg.getInt("http_max_retries", 3),
                cfg.getInt("ws_max_retries", 10),
                cfg.getLong("ws_base_retry_ms", 5000),
                cfg.getLong("ws_max_delay_ms", 60000));
    }

    private static Map<String, PlatformEntry> immutablePlatforms(Map<String, PlatformEntry> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, PlatformEntry> copy = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            String normalizedKey = clean(key).toLowerCase(Locale.ROOT);
            if (!normalizedKey.isEmpty()) {
                copy.put(normalizedKey, value == null ? new PlatformEntry(false, "", "", "") : value);
            }
        });
        return Collections.unmodifiableMap(copy);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizeBaseUrl(String value) {
        String normalized = clean(value);
        while (normalized.endsWith("/") && normalized.length() > 1) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    /** apiKey 的 SHA-256 前缀（16 字符）：指纹只用于相等比较，不存明文，防误日志/调试泄露。 */
    private static String hashKey(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest, 0, 8);
        } catch (java.security.NoSuchAlgorithmException e) {
            // SHA-256 是 JVM 必需算法，理论不会走到；退化用哈希码（仍不泄露明文）
            return Integer.toHexString(key.hashCode());
        }
    }
}
