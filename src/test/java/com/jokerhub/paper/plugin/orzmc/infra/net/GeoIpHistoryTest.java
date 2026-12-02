package com.jokerhub.paper.plugin.orzmc.infra.net;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@link GeoIpHistory} 测试：记录/过期/持久化（重启不清空）/坏文件不挡启动。 */
class GeoIpHistoryTest {

    @Test
    void recordThenGet_returnsEntry() {
        GeoIpHistory history = GeoIpHistory.inMemory();
        history.record("1.2.3.4", "CN");

        GeoIpHistory.Entry entry = history.get("1.2.3.4", Duration.ofDays(30));
        assertNotNull(entry);
        assertEquals("CN", entry.countryCode());
        assertEquals(1, history.size());
    }

    @Test
    void blankOrNull_isIgnored() {
        GeoIpHistory history = GeoIpHistory.inMemory();
        history.record("1.2.3.4", "");
        history.record("", "CN");
        history.record(null, "CN");

        assertEquals(0, history.size());
    }

    @Test
    void get_expiredEntry_returnsNullAndDrops() {
        GeoIpHistory history = GeoIpHistory.inMemory();
        history.record("1.2.3.4", "CN");

        assertNull(history.get("1.2.3.4", Duration.ZERO), "maxAge=0 = 关闭");
        assertNull(history.get("1.2.3.4", Duration.ofMillis(-1)));
        assertNull(history.get("9.9.9.9", Duration.ofDays(30)), "没记录过的 IP 不兜底");
        assertNotNull(history.get("1.2.3.4", Duration.ofDays(30)));
    }

    @Test
    void inMemory_doesNotTouchDisk() {
        GeoIpHistory history = GeoIpHistory.inMemory();
        assertFalse(history.persistent());
        history.record("1.2.3.4", "CN");
        assertNotNull(history.get("1.2.3.4", Duration.ofDays(30)), "内存态仍可用于单测/判定");
    }

    @Test
    void persistence_survivesReopen(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("geoip-history.json");
        GeoIpHistory first = GeoIpHistory.open(file, null);
        first.record("1.2.3.4", "CN");
        first.record("5.6.7.8", "US");
        assertTrue(Files.isRegularFile(file), "记录后应落盘");

        GeoIpHistory reopened = GeoIpHistory.open(file, null);
        assertEquals(2, reopened.size(), "重启后历史应还在（线上误踢正是重启后缓存为空）");
        assertEquals("CN", reopened.get("1.2.3.4", Duration.ofDays(30)).countryCode());
        assertEquals("US", reopened.get("5.6.7.8", Duration.ofDays(30)).countryCode());
    }

    @Test
    void record_sameCountry_doesNotRewriteFile(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("geoip-history.json");
        GeoIpHistory history = GeoIpHistory.open(file, null);
        history.record("1.2.3.4", "CN");
        long firstWrite = Files.getLastModifiedTime(file).toMillis();
        Thread.sleep(20);
        history.record("1.2.3.4", "CN");

        assertEquals(firstWrite, Files.getLastModifiedTime(file).toMillis(), "国家码没变不应重复写盘");
    }

    @Test
    void corruptFile_loadsAsEmptyAndKeepsWorking(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("geoip-history.json");
        Files.writeString(file, "{not json");

        GeoIpHistory history = GeoIpHistory.open(file, null);

        assertEquals(0, history.size());
        history.record("1.2.3.4", "CN");
        assertEquals("CN", history.get("1.2.3.4", Duration.ofDays(30)).countryCode());
        assertEquals(
                "CN",
                GeoIpHistory.open(file, null)
                        .get("1.2.3.4", Duration.ofDays(30))
                        .countryCode());
    }

    @Test
    void futureTimestamp_isIgnored(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("geoip-history.json");
        long future = System.currentTimeMillis() + Duration.ofDays(10).toMillis();
        Files.writeString(file, "{\"version\":1,\"entries\":{\"1.2.3.4\":{\"cc\":\"CN\",\"at\":" + future + "}}}");

        assertEquals(0, GeoIpHistory.open(file, null).size(), "时钟漂移/坏数据宁可不兜底");
    }

    @Test
    void describeAge_humanReadable() {
        long now = System.currentTimeMillis();
        assertEquals("0 小时前", GeoIpHistory.describeAge(new GeoIpHistory.Entry("CN", now)));
        assertEquals(
                "2 天前",
                GeoIpHistory.describeAge(
                        new GeoIpHistory.Entry("CN", now - Duration.ofDays(2).toMillis())));
    }

    @Test
    void load_ignoresMalformedEntries(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("geoip-history.json");
        Files.writeString(
                file,
                "{\"version\":1,\"entries\":{"
                        + "\"1.1.1.1\":{\"at\":1},"
                        + "\"2.2.2.2\":{\"cc\":\"CN\"},"
                        + "\"3.3.3.3\":{\"cc\":\"CN\",\"at\":0},"
                        + "\"4.4.4.4\":\"not-an-object\","
                        + "\"5.5.5.5\":{\"cc\":\"CN\",\"at\":"
                        + System.currentTimeMillis() + "}}}");

        GeoIpHistory history = GeoIpHistory.open(file, null);

        assertEquals(1, history.size(), "只有合法条目应被载入");
        assertEquals("CN", history.get("5.5.5.5", Duration.ofDays(30)).countryCode());
    }

    @Test
    void load_missingEntriesNode_isTreatedAsEmpty(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("geoip-history.json");
        Files.writeString(file, "{\"version\":1}");
        assertEquals(0, GeoIpHistory.open(file, null).size());
    }

    @Test
    void open_nonexistentFile_keepsWorking(@TempDir Path dir) {
        GeoIpHistory history = GeoIpHistory.open(dir.resolve("nope/geoip-history.json"), null);
        assertTrue(history.persistent());
        assertEquals(0, history.size());
        history.record("1.2.3.4", "CN");
        assertNotNull(history.get("1.2.3.4", Duration.ofDays(1)), "首次写入应自动建目录");
    }

    @Test
    void record_overCapacity_trimOldest() {
        GeoIpHistory history = GeoIpHistory.inMemory(); // 内存态：不写盘，插入 8000+ 条也很快
        int total = GeoIpHistory.MAX_ENTRIES + 200;
        for (int i = 0; i < total; i++) {
            history.record("10.0." + (i / 256) + "." + (i % 256), "CN");
        }
        assertTrue(history.size() <= GeoIpHistory.MAX_ENTRIES, "超过上限应丢最旧，实际 " + history.size());
        assertNotNull(
                history.get("10.0." + ((total - 1) / 256) + "." + ((total - 1) % 256), Duration.ofDays(1)), "最新的那条应保留");
    }

    @Test
    void snapshot_containsCountryAndAge() {
        GeoIpHistory history = GeoIpHistory.inMemory();
        history.record("1.2.3.4", "CN");
        assertTrue(
                history.snapshot().get("1.2.3.4").startsWith("CN@"),
                history.snapshot().toString());
    }
}
