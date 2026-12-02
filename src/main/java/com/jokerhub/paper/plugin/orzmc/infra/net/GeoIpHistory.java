package com.jokerhub.paper.plugin.orzmc.infra.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 每个 IP 的「上次成功解析到的国家码」历史（**持久化**），用于解析失败时的兜底。
 *
 * <p><b>为什么需要（2026-12 线上验收）</b>：登录判定依赖跨境 HTTPS，一次几秒钟的
 * DNS/连接抖动就能让<b>两家源同时</b>打满单源硬上限（实测日志：
 * {@code geojs: timeout(2150ms 单源硬上限…); countryis: timeout(2150ms…)}），7 秒后同一 IP
 * 又能 702ms 查到。玩家因此被 fail-close 踢掉，而他的 IP 几分钟前还是正常解析过的。</p>
 *
 * <p><b>为什么安全</b>：键是 <b>IP</b>（不是玩家），同一个人从同一 IP 访问时国家码几乎不会变；
 * 只有「过去 N 天内该 IP 被成功解析过」才复用，且复用结果照样过白名单比对——它把
 * 「网络抖一下就把人踢了」变成「用已知的、这条 IP 自己的解析结果」，比全局 {@code fail_open}
 * （地区不明的任何人都放进来）安全得多。</p>
 *
 * <p><b>存储</b>：JSON 落在插件数据目录（{@code geoip-history.json}），重启不清空——
 * 线上那次误踢正是「刚换版本重启 → 内存缓存空 → 首个玩家撞上抖动」。</p>
 */
public final class GeoIpHistory {
    /** 历史条目上限：超过后丢弃最旧的 1/4（低流量下永远碰不到，防止被扫端口刷爆文件）。 */
    static final int MAX_ENTRIES = 8192;

    private static final int FORMAT_VERSION = 1;

    /** 单条历史：国家码 + 记录时刻。 */
    public record Entry(String countryCode, long recordedAtMillis) {
        /** 距今多少天（日志用；负数按 0 处理）。 */
        public long ageDays(long nowMillis) {
            return Math.max(
                    0L,
                    Duration.ofMillis(Math.max(0L, nowMillis - recordedAtMillis))
                            .toDays());
        }
    }

    private final Path file;
    private final Logger logger;
    private final ConcurrentMap<String, Entry> entries = new ConcurrentHashMap<>();

    private GeoIpHistory(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    /** 打开（并加载）指定文件；{@code file == null} = 关闭历史兜底（不读写任何文件）。 */
    public static GeoIpHistory open(Path file, Logger logger) {
        GeoIpHistory history = new GeoIpHistory(file, logger);
        history.load();
        return history;
    }

    /** 内存态（单测/不落盘）。 */
    public static GeoIpHistory inMemory() {
        return new GeoIpHistory(null, null);
    }

    /** 是否落盘（{@code false} = 纯内存态，单测/不启用文件；判定逻辑照常工作）。 */
    public boolean persistent() {
        return file != null;
    }

    /**
     * 取 {@code maxAge} 内的历史记录；过期/不存在 → {@code null}。
     *
     * @param maxAge 允许的最大年龄（{@code <=0} → 视为关闭，直接返回 null）
     */
    public Entry get(String ipAddress, Duration maxAge) {
        if (ipAddress == null || maxAge == null || maxAge.isZero() || maxAge.isNegative()) {
            return null;
        }
        Entry entry = entries.get(ipAddress);
        if (entry == null) {
            return null;
        }
        if (System.currentTimeMillis() - entry.recordedAtMillis() > maxAge.toMillis()) {
            entries.remove(ipAddress, entry);
            return null;
        }
        return entry;
    }

    /** 记录一次成功解析（国家码空白/未启用 → 忽略）。 */
    public void record(String ipAddress, String countryCode) {
        if (ipAddress == null || ipAddress.isBlank() || countryCode == null || countryCode.isBlank()) {
            return;
        }
        Entry previous = entries.put(ipAddress, new Entry(countryCode, System.currentTimeMillis()));
        if (entries.size() > MAX_ENTRIES) {
            trim();
        }
        // 国家码没变就不重复落盘：常客不会每次登录都写文件
        if (previous == null || !countryCode.equals(previous.countryCode())) {
            save();
        }
    }

    /** 当前条目数（测试/诊断用）。 */
    public int size() {
        return entries.size();
    }

    private void trim() {
        int target = MAX_ENTRIES * 3 / 4;
        entries.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(java.util.Comparator.comparingLong(Entry::recordedAtMillis)))
                .limit(Math.max(0, entries.size() - target))
                .map(Map.Entry::getKey)
                .forEach(entries::remove);
    }

    private void load() {
        if (!persistent() || !Files.isRegularFile(file)) {
            return;
        }
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonElement raw = root.get("entries");
            if (raw == null || !raw.isJsonObject()) {
                return;
            }
            long now = System.currentTimeMillis();
            for (Map.Entry<String, JsonElement> e : raw.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject obj = e.getValue().getAsJsonObject();
                JsonElement cc = obj.get("cc");
                JsonElement at = obj.get("at");
                if (cc == null || cc.isJsonNull() || at == null) {
                    continue;
                }
                long recordedAt = at.getAsLong();
                if (recordedAt <= 0 || recordedAt > now + Duration.ofDays(1).toMillis()) {
                    continue; // 时钟漂移/坏数据：宁可不兜底
                }
                entries.put(e.getKey(), new Entry(cc.getAsString(), recordedAt));
            }
        } catch (Exception ex) {
            // 文件坏了不能挡住插件启动：当作空历史（下次成功解析会重写）
            log(Level.WARNING, "[geoip] 历史缓存读取失败，按空处理: " + ex);
        }
    }

    /** 落盘（临时文件 + 原子替换，避免半截文件）。同步写：文件很小，且只在国家码变化时触发。 */
    synchronized void save() {
        if (!persistent()) {
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty("version", FORMAT_VERSION);
        JsonObject payload = new JsonObject();
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("cc", e.getValue().countryCode());
            obj.addProperty("at", e.getValue().recordedAtMillis());
            payload.add(e.getKey(), obj);
        }
        root.add("entries", payload);
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, root.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            log(Level.WARNING, "[geoip] 历史缓存写入失败（不影响判定）: " + ex);
        }
    }

    /** 最后写入时刻的 ISO 形式（诊断/日志用）。 */
    public static String describeAge(Entry entry) {
        long days = entry.ageDays(System.currentTimeMillis());
        if (days >= 1) {
            return days + " 天前";
        }
        long hours = Duration.ofMillis(System.currentTimeMillis() - entry.recordedAtMillis())
                .toHours();
        return Math.max(0L, hours) + " 小时前";
    }

    private void log(Level level, String message) {
        if (logger != null) {
            logger.log(level, message);
        }
    }

    /** 供诊断：条目快照（IP → 记录时刻 ISO），避免外部直接摸内部 map。 */
    public Map<String, String> snapshot() {
        Instant now = Instant.now();
        Map<String, String> out = new java.util.TreeMap<>();
        entries.forEach((ip, e) -> out.put(
                ip,
                e.countryCode() + "@" + Instant.ofEpochMilli(e.recordedAtMillis())
                        + (now.toEpochMilli() > e.recordedAtMillis()
                                ? "（" + e.ageDays(now.toEpochMilli()) + " 天前）"
                                : "")));
        return out;
    }
}
