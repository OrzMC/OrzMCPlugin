package com.jokerhub.paper.plugin.orzmc.infra.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigHealthCheckTest {

    private YamlConfiguration config;
    private YamlConfiguration bot;
    private YamlConfiguration templates;
    private YamlConfiguration portals;
    private YamlConfiguration easybot;
    private YamlConfiguration accessRules;
    private final YamlConfiguration im = new YamlConfiguration();
    /** guide_book.yml 为运行时数据文件：give it a minimal valid v2 config so unrelated cases stay issue-free. */
    private final YamlConfiguration guideBook = new YamlConfiguration();

    private Function<String, FileConfiguration> provider;

    @BeforeEach
    void setUp() {
        config = new YamlConfiguration();
        bot = new YamlConfiguration();
        templates = new YamlConfiguration();
        portals = new YamlConfiguration();
        easybot = new YamlConfiguration();
        accessRules = new YamlConfiguration();
        guideBook.set("pages", List.of(List.of("欢迎")));
        provider = name -> switch (name) {
            case "config" -> config;
            case "bot" -> bot;
            case "templates" -> templates;
            case "portals" -> portals;
            case "easybot" -> easybot;
            case "access_rules" -> accessRules;
            case "im" -> im;
            case "guide_book" -> guideBook;
            default -> null;
        };
    }

    private List<String> runValidate() {
        return ConfigHealthCheck.validateAll(provider);
    }

    private void addFullValidConfig_whitelist() {
        config.createSection("whitelist");
        config.getConfigurationSection("whitelist").set("force_whitelist", true);
        config.getConfigurationSection("whitelist").set("cleanup_inactive_days", 90);
        config.getConfigurationSection("whitelist").set("pagination_delay_ticks", 5);
        config.getConfigurationSection("whitelist").createSection("kick_message");
        config.getConfigurationSection("whitelist")
                .getConfigurationSection("kick_message")
                .set("title", "欢迎");
        config.getConfigurationSection("whitelist")
                .getConfigurationSection("kick_message")
                .set("qq_group_id", "123456");
        config.getConfigurationSection("whitelist")
                .getConfigurationSection("kick_message")
                .set("ups", List.of("item1"));
    }

    private void addFullValidConfig_maintenance() {
        // 维护场景文案已迁 templates.yml；maintenance 段仅剩开关/阈值/保留数
        config.createSection("maintenance");
        config.getConfigurationSection("maintenance").set("optimize_enabled", true);
        config.getConfigurationSection("maintenance").set("optimize_tick_time_threshold", 300);
        config.getConfigurationSection("maintenance").set("backup_retention_count", 5);
    }

    private void addFullValidConfig_tnt() {
        config.createSection("tnt");
        config.getConfigurationSection("tnt").set("enable", false);
        config.getConfigurationSection("tnt").set("enable_respawn_anchor", false);
        config.getConfigurationSection("tnt").set("place_cooldown", 5);
        config.getConfigurationSection("tnt").set("whitelist", List.of());
        config.getConfigurationSection("tnt").set("exempt_entities", List.of());
    }

    private void addFullValidConfig_playerNotify() {
        config.createSection("player_notify");
        config.getConfigurationSection("player_notify").set("enabled_join", true);
        config.getConfigurationSection("player_notify").set("enabled_quit", true);
        config.getConfigurationSection("player_notify").set("enabled_kick", true);
        config.getConfigurationSection("player_notify").set("window_ms", 1000L);
        config.getConfigurationSection("player_notify").set("max_list_items", 6);
    }

    private void addFullValidConfig_geoip() {
        config.createSection("geoip").set("allow_country_code", List.of("CN", "HK"));
    }

    private void addFullValidConfig_guard() {
        config.createSection("guard");
        config.getConfigurationSection("guard").set("enabled", true);
        config.getConfigurationSection("guard").set("notify_admins", true);
        config.getConfigurationSection("guard").set("audit_enabled", true);
        config.getConfigurationSection("guard").set("blocked_commands", List.of("op", "reload"));
    }

    private void addFullValidConfig_chat() {
        config.createSection("chat");
        config.getConfigurationSection("chat").set("enabled", true);
        config.getConfigurationSection("chat").set("max_messages_per_minute", 20);
        config.getConfigurationSection("chat").set("detect_links", true);
        config.getConfigurationSection("chat").set("detect_repeat", true);
        config.getConfigurationSection("chat").set("message", "请勿刷屏或发送广告");
    }

    private void addFullValidConfig_exploitHardening() {
        config.createSection("exploit_hardening");
        config.getConfigurationSection("exploit_hardening").set("enabled", true);
        config.getConfigurationSection("exploit_hardening").set("book_enabled", true);
        config.getConfigurationSection("exploit_hardening").set("book_max_pages", 100);
        config.getConfigurationSection("exploit_hardening").set("item_enabled", true);
        config.getConfigurationSection("exploit_hardening").set("item_max_attribute_modifiers", 6);
        config.getConfigurationSection("exploit_hardening").set("entity_enabled", true);
        config.getConfigurationSection("exploit_hardening").set("entity_max_per_chunk", 128);
        config.getConfigurationSection("exploit_hardening").set("notify_admins", true);
        config.getConfigurationSection("exploit_hardening").set("message", "检测到异常内容，已自动处理");
    }

    private void addFullValidConfig_loginRateLimit() {
        config.createSection("login_rate_limit");
        config.getConfigurationSection("login_rate_limit").set("enabled", true);
        config.getConfigurationSection("login_rate_limit").set("max_login_attempts_per_minute", 20);
        config.getConfigurationSection("login_rate_limit").set("max_concurrent_per_ip", 5);
        config.getConfigurationSection("login_rate_limit").set("notify_admins", true);
        config.getConfigurationSection("login_rate_limit").set("message", "登录过于频繁，请稍后再试");
    }

    private void addFullValidConfig_commandPolicies() {
        config.createSection("command_policies");
        config.getConfigurationSection("command_policies").createSection("tpbow");
        config.getConfigurationSection("command_policies")
                .getConfigurationSection("tpbow")
                .set("cooldown_secs", 3);
        config.getConfigurationSection("command_policies")
                .getConfigurationSection("tpbow")
                .set("admin_only", false);
    }

    private void addFullValidConfig_rankColors() {
        config.createSection("rank_colors");
        config.getConfigurationSection("rank_colors").set("enabled", true);
        config.getConfigurationSection("rank_colors").set("nametag_enabled", true);
        config.getConfigurationSection("rank_colors").set("tab_enabled", false);
        config.getConfigurationSection("rank_colors").set("op_color", "gold");
        config.getConfigurationSection("rank_colors").createSection("colors");
        config.getConfigurationSection("rank_colors")
                .getConfigurationSection("colors")
                .set("default", "gray");
        config.getConfigurationSection("rank_colors")
                .getConfigurationSection("colors")
                .set("member", "aqua");
        config.getConfigurationSection("rank_colors")
                .getConfigurationSection("colors")
                .set("builder", "green");
        config.getConfigurationSection("rank_colors")
                .getConfigurationSection("colors")
                .set("admin", "red");
    }

    private void addFullValidConfig_accessRules() {
        accessRules.set("ip_blacklist", List.of());
        accessRules.set("player_name_rules", List.of());
    }

    private void addFullValidConfig_bot() {
        bot.set("enable_qq_bot", true);
        bot.set("enable_discord_bot", false);
        bot.set("enable_lark_bot", false);
        bot.set("cmd_prompt_char", "$");
        bot.set("http_connect_timeout_seconds", 3);
        bot.set("http_request_timeout_seconds", 3);
        bot.set("http_max_retries", 3);
    }

    private void addFullValidConfig_templates() {
        addMinimalValidConfig_templates();
    }

    private void addMinimalValidConfig_templates() {
        templates.set("templates.player_join", "x");
        templates.set("templates.player_quit", "x");
        templates.set("templates.player_kick", "x");
        templates.set("templates.coord.scale", 1.0);
        templates.set("templates.coord.precision", 2);
        templates.set("templates.coord.unit_label", "block");
        templates.set("templates.progress_units.rate", "per_sec");
        templates.set("templates.progress_units.eta", "ms");
        templates.set("templates.locale", "zh-CN");
        templates.set("templates.world_alias.world", "主世界");
        templates.set("templates.world_alias.world_nether", "下界");
        templates.set("templates.world_alias.world_the_end", "末地");

        // 全部模板事件 key 由 ConfigHealthCheck 全量校验（TemplateKeys.ALL 为唯一事实源），
        // 故「健康」夹具直接遍历 ALL 填充，避免与 ALL 扩展脱节后误报缺失。
        for (String key : TemplateKeys.ALL) {
            templates.set("templates." + key, "x");
        }

        templates.createSection("styles").createSection("colors");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("success", "#00FF00");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("info", "#0000FF");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("warn", "#FFFF00");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("error", "#FF0000");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("coord", "#00FFFF");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("player", "#FFD700");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("unknown", "#808080");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("tnt_alert", "#FF4500");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("explosion_alert", "#FF6347");
    }

    // ================================================================
    // Happy path
    // ================================================================

    @Test
    void fullValidConfig_returnsNoIssues() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_playerNotify();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_guard();
        addFullValidConfig_chat();
        addFullValidConfig_loginRateLimit();
        addFullValidConfig_exploitHardening();
        addFullValidConfig_rankColors();
        addFullValidConfig_bot();
        addFullValidConfig_templates();
        addFullValidConfig_accessRules();
        List<String> issues = runValidate();
        assertTrue(issues.isEmpty(), "预期无问题，实际: " + issues);
    }

    @Test
    void accessRules_invalidPlayerRuleType_reportsIssue() {
        addFullValidConfig_accessRules();
        accessRules.set("player_name_rules", List.of(java.util.Map.of("type", "unknown", "value", "bot_")));

        List<String> issues = runValidate();

        assertTrue(issues.contains("非法: access_rules.player_name_rules.type 'unknown' 不在支持范围"), "实际问题: " + issues);
    }

    @Test
    void accessRules_invalidRegex_reportsIssue() {
        addFullValidConfig_accessRules();
        accessRules.set("player_name_rules", List.of(java.util.Map.of("type", "regex", "value", "[")));

        List<String> issues = runValidate();

        assertTrue(issues.stream().anyMatch(line -> line.contains("正则无法编译")), "实际问题: " + issues);
    }

    @Test
    void accessRules_trailingSpaceType_notReportedAsInvalid() {
        // 运行时 MatchType.from() 对 type trim 后解析，校验同样 trim——带尾随空格的类型不误报
        addFullValidConfig_accessRules();
        accessRules.set("player_name_rules", List.of(java.util.Map.of("type", "prefix ", "value", "bot_")));

        List<String> issues = runValidate();

        assertTrue(issues.stream().noneMatch(line -> line.contains("不在支持范围")), "实际问题: " + issues);
    }

    @Test
    void accessRules_whitespaceOnlyValue_reportsMissingValue() {
        // 运行时 isBlank 丢弃纯空白值，校验同口径视为缺值——避免「校验通过但规则无效」的假安全感
        addFullValidConfig_accessRules();
        accessRules.set("player_name_rules", List.of(java.util.Map.of("type", "prefix", "value", "   ")));

        List<String> issues = runValidate();

        assertTrue(issues.contains("非法: access_rules.player_name_rules 条目缺少 type/value"), "实际问题: " + issues);
    }

    // ================================================================
    // geoip（无默认键：缺失放宽限制，必须有告警）
    // ================================================================

    @Test
    void geoip_missingAllowCountryCode_reportsSuggestion() {
        // 无默认键（governance §3.7）：缺失 ⇒ 静默变为「不限地区」（放宽限制）→ 必须给建议级提示
        config.createSection("geoip");

        List<String> issues = runValidate();

        assertTrue(issues.contains("建议: geoip.allow_country_code 未配置，默认允许所有地区"), "实际问题: " + issues);
    }

    // ================================================================
    // rank_colors
    // ================================================================

    @Test
    void rankColors_missingSection_reportsSuggestion() {
        List<String> issues = runValidate();

        assertTrue(issues.contains("建议: config.yml 缺失 rank_colors 配置段，将使用默认配置（Tab 着色默认关闭）"), "实际问题: " + issues);
    }

    @Test
    void rankColors_enabledWrongType_reportsIssue() {
        config.createSection("rank_colors");
        config.getConfigurationSection("rank_colors").set("enabled", "yes");

        List<String> issues = runValidate();

        assertTrue(issues.contains("类型错误: rank_colors.enabled 需为布尔值"), "实际问题: " + issues);
    }

    @Test
    void rankColors_invalidOpColor_reportsIssue() {
        config.createSection("rank_colors");
        config.getConfigurationSection("rank_colors").set("op_color", "notacolor");

        List<String> issues = runValidate();

        assertTrue(issues.stream().anyMatch(line -> line.startsWith("非法: rank_colors.op_color")), "实际问题: " + issues);
    }

    @Test
    void rankColors_invalidNamedColor_reportsIssue() {
        config.createSection("rank_colors");
        config.getConfigurationSection("rank_colors").createSection("colors");
        config.getConfigurationSection("rank_colors")
                .getConfigurationSection("colors")
                .set("default", "#zzz");

        List<String> issues = runValidate();

        assertTrue(
                issues.stream().anyMatch(line -> line.startsWith("非法: rank_colors.colors.default")), "实际问题: " + issues);
    }

    @Test
    void rankColors_validHexAndNamedColors_accepted() {
        addFullValidConfig_rankColors();
        config.getConfigurationSection("rank_colors").set("op_color", "#ffaa00");

        List<String> issues = runValidate();

        assertFalse(issues.stream().anyMatch(line -> line.startsWith("非法: rank_colors")), "实际问题: " + issues);
    }

    // ================================================================
    // Null providers
    // ================================================================

    @Test
    void nullConfig_returnsError() {
        provider = name -> null;
        List<String> issues = runValidate();
        assertTrue(issues.contains("config.yml 未加载"));
        assertTrue(issues.contains("templates.yml 未加载"));
        assertTrue(issues.contains("portals.yml 未加载"));
        assertTrue(issues.contains("easybot.yml 未加载"));
    }

    // ================================================================
    // Whitelist section
    // ================================================================

    @Test
    void missingWhitelistSection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        config.set("whitelist", null);
        List<String> issues = runValidate();
        assertTrue(issues.contains("config.yml 缺失 whitelist 配置段"));
    }

    @Test
    void whitelistForceWhitelistWrongType_reportsIssue() {
        config.createSection("whitelist").set("force_whitelist", "not_boolean");
        addFullValidConfig_whitelist_helper();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: whitelist.force_whitelist 需为布尔值"));
    }

    private void addFullValidConfig_whitelist_helper() {
        if (config.getConfigurationSection("whitelist") != null) {
            config.getConfigurationSection("whitelist").set("cleanup_inactive_days", 90);
            config.getConfigurationSection("whitelist").set("pagination_delay_ticks", 5);
            config.getConfigurationSection("whitelist")
                    .createSection("kick_message")
                    .set("title", "欢迎");
            config.getConfigurationSection("whitelist")
                    .getConfigurationSection("kick_message")
                    .set("qq_group_id", "123");
            config.getConfigurationSection("whitelist")
                    .getConfigurationSection("kick_message")
                    .set("ups", List.of("x"));
        }
    }

    @Test
    void whitelistNegativeCleanupDays_reportsIssue() {
        addFullValidConfig_whitelist(); // sets all whitelist values
        config.getConfigurationSection("whitelist").set("cleanup_inactive_days", -1);
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: whitelist.cleanup_inactive_days 必须为正数"));
    }

    @Test
    void whitelistNegativePaginationTicks_reportsIssue() {
        addFullValidConfig_whitelist();
        config.getConfigurationSection("whitelist").set("pagination_delay_ticks", -5);
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: whitelist.pagination_delay_ticks 不得为负数"));
    }

    @Test
    void whitelistMissingKickMessage_reportsIssue() {
        config.createSection("whitelist").set("force_whitelist", true);
        config.getConfigurationSection("whitelist").set("cleanup_inactive_days", 90);
        config.getConfigurationSection("whitelist").set("pagination_delay_ticks", 5);
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("缺失: whitelist.kick_message 未配置"));
    }

    @Test
    void whitelistEmptyKickTitle_reportsIssue() {
        config.createSection("whitelist").set("force_whitelist", true);
        config.getConfigurationSection("whitelist").set("cleanup_inactive_days", 90);
        config.getConfigurationSection("whitelist").set("pagination_delay_ticks", 5);
        config.getConfigurationSection("whitelist")
                .createSection("kick_message")
                .set("title", "");
        config.getConfigurationSection("whitelist")
                .getConfigurationSection("kick_message")
                .set("qq_group_id", "123");
        config.getConfigurationSection("whitelist")
                .getConfigurationSection("kick_message")
                .set("ups", List.of("x"));
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("缺失: whitelist.kick_message.title 不可为空"));
    }

    @Test
    void whitelistMissingUps_reportsIssue() {
        config.createSection("whitelist").set("force_whitelist", true);
        config.getConfigurationSection("whitelist").set("cleanup_inactive_days", 90);
        config.getConfigurationSection("whitelist").set("pagination_delay_ticks", 5);
        config.getConfigurationSection("whitelist")
                .createSection("kick_message")
                .set("title", "欢迎");
        config.getConfigurationSection("whitelist")
                .getConfigurationSection("kick_message")
                .set("qq_group_id", "123");
        // no "ups" set
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("缺失: whitelist.kick_message.ups 至少需要一项"));
    }

    // ================================================================
    // Maintenance section
    // ================================================================

    @Test
    void missingMaintenanceSection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no maintenance section
        List<String> issues = runValidate();
        assertTrue(issues.contains("config.yml 缺失 maintenance 配置段"));
    }

    @Test
    void maintenanceOptimizeEnabledWrongType_reportsIssue() {
        config.createSection("maintenance").set("optimize_enabled", "string");
        addFullValidConfig_whitelist();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: maintenance.optimize_enabled 需为布尔值"));
    }

    @Test
    void maintenanceNegativeThreshold_reportsIssue() {
        config.createSection("maintenance").set("optimize_enabled", true);
        config.getConfigurationSection("maintenance").set("optimize_tick_time_threshold", -1);
        config.getConfigurationSection("maintenance").set("backup_retention_count", 5);
        addFullValidConfig_whitelist();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: maintenance.optimize_tick_time_threshold 必须为正数"));
    }

    @Test
    void maintenanceNegativeRetention_reportsIssue() {
        config.createSection("maintenance").set("optimize_enabled", true);
        config.getConfigurationSection("maintenance").set("optimize_tick_time_threshold", 300);
        config.getConfigurationSection("maintenance").set("backup_retention_count", -1);
        addFullValidConfig_whitelist();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: maintenance.backup_retention_count 不得为负数"));
    }

    @Test
    void maintenanceMissingMotdKeys_noLongerChecked() {
        // motd 键已迁 templates.yml（maintenance_motd_*）；config.yml maintenance 段无 motd 键不再告警缺失
        config.createSection("maintenance").set("optimize_enabled", true);
        config.getConfigurationSection("maintenance").set("optimize_tick_time_threshold", 300);
        config.getConfigurationSection("maintenance").set("backup_retention_count", 5);
        addFullValidConfig_whitelist();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertFalse(issues.contains("缺失: maintenance.backup_maintenance_motd"));
    }

    // ================================================================
    // TNT section
    // ================================================================

    @Test
    void missingTntSection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no tnt section
        List<String> issues = runValidate();
        assertTrue(issues.contains("config.yml 缺失 tnt 配置段"));
    }

    @Test
    void tntEnableWrongType_reportsIssue() {
        config.createSection("tnt").set("enable", "yes");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: tnt.enable 需为布尔值"));
    }

    @Test
    void tntNegativeCooldown_reportsIssue() {
        config.createSection("tnt").set("place_cooldown", -1);
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: tnt.place_cooldown 不得为负数"));
    }

    @Test
    void tntNonPositiveAggregateWindow_reportsIssue() {
        config.createSection("tnt").set("notify_aggregate_ms", 0L);
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: tnt.notify_aggregate_ms 必须为正数（≤0 会回退默认 3000ms，静默关闭防刷屏）"));
    }

    @Test
    void missingPlayerNotifySection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("建议: config.yml 缺失 player_notify 配置段，将使用默认配置（窗口 1000ms，三类通知启用）"));
    }

    @Test
    void playerNotifyNonPositiveWindow_reportsIssue() {
        addFullValidConfig_playerNotify();
        config.getConfigurationSection("player_notify").set("window_ms", -1L);
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: player_notify.window_ms 必须为正数（≤0 会回退默认 1000ms，静默关闭防刷屏）"));
    }

    @Test
    void playerNotifyMaxListBelowOne_reportsIssue() {
        addFullValidConfig_playerNotify();
        config.getConfigurationSection("player_notify").set("max_list_items", 0);
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: player_notify.max_list_items 不得小于 1"));
    }

    @Test
    void playerNotifyWrongToggleTypes_reportIssue() {
        addFullValidConfig_playerNotify();
        config.getConfigurationSection("player_notify").set("enabled_join", "yes");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: player_notify.enabled_join 需为布尔值"));
    }

    @Test
    void missingGuardSection_reportsSuggestion() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no guard section
        List<String> issues = runValidate();
        assertTrue(issues.contains("建议: config.yml 缺失 guard 配置段，将使用默认配置（危险命令拦截开启）"));
    }

    @Test
    void missingChatSection_reportsSuggestion() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no chat section
        List<String> issues = runValidate();
        assertTrue(issues.contains("建议: config.yml 缺失 chat 配置段，将使用默认配置（聊天反垃圾开启）"));
    }

    @Test
    void missingLoginRateLimitSection_reportsSuggestion() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no login_rate_limit section
        List<String> issues = runValidate();
        assertTrue(issues.contains("建议: config.yml 缺失 login_rate_limit 配置段，将使用默认配置（进服限流开启）"));
    }

    @Test
    void loginRateLimitWrongTypes_reportIssues() {
        config.createSection("login_rate_limit").set("enabled", "yes");
        config.getConfigurationSection("login_rate_limit").set("max_login_attempts_per_minute", 0);
        config.getConfigurationSection("login_rate_limit").set("max_concurrent_per_ip", 0);
        config.getConfigurationSection("login_rate_limit").set("notify_admins", "yes");
        config.getConfigurationSection("login_rate_limit").set("message", "");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: login_rate_limit.enabled 需为布尔值"));
        assertTrue(issues.contains("非法: login_rate_limit.max_login_attempts_per_minute 不得小于 1"));
        assertTrue(issues.contains("非法: login_rate_limit.max_concurrent_per_ip 不得小于 1"));
        assertTrue(issues.contains("类型错误: login_rate_limit.notify_admins 需为布尔值"));
        assertTrue(issues.contains("缺失: login_rate_limit.message 不可为空"));
    }

    @Test
    void missingExploitHardeningSection_reportsSuggestion() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no exploit_hardening section
        List<String> issues = runValidate();
        assertTrue(issues.contains("建议: config.yml 缺失 exploit_hardening 配置段，将使用默认配置（漏洞加固开启）"));
    }

    @Test
    void exploitHardeningWrongTypes_reportIssues() {
        config.createSection("exploit_hardening").set("enabled", "yes");
        config.getConfigurationSection("exploit_hardening").set("book_enabled", "yes");
        config.getConfigurationSection("exploit_hardening").set("book_max_pages", 0);
        config.getConfigurationSection("exploit_hardening").set("item_max_attribute_modifiers", 0);
        config.getConfigurationSection("exploit_hardening").set("entity_enabled", "yes");
        config.getConfigurationSection("exploit_hardening").set("entity_max_per_chunk", 0);
        config.getConfigurationSection("exploit_hardening").set("notify_admins", "yes");
        config.getConfigurationSection("exploit_hardening").set("message", "");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: exploit_hardening.enabled 需为布尔值"));
        assertTrue(issues.contains("类型错误: exploit_hardening.book_enabled 需为布尔值"));
        assertTrue(issues.contains("非法: exploit_hardening.book_max_pages 不得小于 1"));
        assertTrue(issues.contains("非法: exploit_hardening.item_max_attribute_modifiers 不得小于 1"));
        assertTrue(issues.contains("类型错误: exploit_hardening.entity_enabled 需为布尔值"));
        assertTrue(issues.contains("非法: exploit_hardening.entity_max_per_chunk 不得小于 1"));
        assertTrue(issues.contains("类型错误: exploit_hardening.notify_admins 需为布尔值"));
        assertTrue(issues.contains("缺失: exploit_hardening.message 不可为空"));
    }

    @Test
    void chatWrongTypes_reportIssues() {
        config.createSection("chat").set("enabled", "yes");
        config.getConfigurationSection("chat").set("max_messages_per_minute", 0);
        config.getConfigurationSection("chat").set("detect_links", "yes");
        config.getConfigurationSection("chat").set("detect_repeat", 1);
        config.getConfigurationSection("chat").set("message", "");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: chat.enabled 需为布尔值"));
        assertTrue(issues.contains("非法: chat.max_messages_per_minute 不得小于 1"));
        assertTrue(issues.contains("类型错误: chat.detect_links 需为布尔值"));
        assertTrue(issues.contains("类型错误: chat.detect_repeat 需为布尔值"));
        assertTrue(issues.contains("缺失: chat.message 不可为空"));
    }

    @Test
    void guardWrongTypes_reportIssues() {
        config.createSection("guard").set("enabled", "yes");
        config.getConfigurationSection("guard").set("notify_admins", "yes");
        config.getConfigurationSection("guard").set("audit_enabled", 1);
        config.getConfigurationSection("guard").set("blocked_commands", "op,reload");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: guard.enabled 需为布尔值"));
        assertTrue(issues.contains("类型错误: guard.notify_admins 需为布尔值"));
        assertTrue(issues.contains("类型错误: guard.audit_enabled 需为布尔值"));
        assertTrue(issues.contains("类型错误: guard.blocked_commands 需为列表"));
    }

    @Test
    void tntWhitelistWrongType_reportsIssue() {
        config.createSection("tnt").set("whitelist", "not_a_list");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: tnt.whitelist 需为列表"));
    }

    @Test
    void tntExemptEntitiesWrongType_reportsIssue() {
        config.createSection("tnt").set("exempt_entities", "not_a_list");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: tnt.exempt_entities 需为列表"));
    }

    // ================================================================
    // GeoIP section
    // ================================================================

    @Test
    void missingGeoIpSection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no geoip section
        List<String> issues = runValidate();
        assertTrue(issues.contains("config.yml 缺失 geoip 配置段"));
    }

    @Test
    void geoIpNullCodeList_reportsSuggestion() {
        config.createSection("geoip");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("建议: geoip.allow_country_code 未配置，默认允许所有地区"));
    }

    @Test
    void geoIpCodeListWrongType_reportsIssue() {
        config.createSection("geoip").set("allow_country_code", "CN,HK");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: geoip.allow_country_code 需为列表"));
    }

    @Test
    void geoIpInvalidCountryCode_reportsIssue() {
        config.createSection("geoip").set("allow_country_code", List.of("cn", "USA"));
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: geoip.allow_country_code 'cn' 必须为大写两位国家码"));
        assertTrue(issues.contains("非法: geoip.allow_country_code 'USA' 必须为大写两位国家码"));
    }

    @Test
    void geoIpNullEntry_reportsIssue() {
        List<Object> codes = new ArrayList<>();
        codes.add(null);
        config.createSection("geoip").set("allow_country_code", codes);
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: geoip.allow_country_code 不允许空项"));
    }

    // ================================================================
    // Command policies section
    // ================================================================

    @Test
    void missingCommandPoliciesSection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // no command_policies section
        List<String> issues = runValidate();
        assertTrue(issues.contains("config.yml 缺失 command_policies 配置段"));
    }

    @Test
    void commandPolicyNegativeCooldown_reportsIssue() {
        config.createSection("command_policies");
        config.getConfigurationSection("command_policies")
                .createSection("tpbow")
                .set("cooldown_secs", -1);
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: command_policies.tpbow.cooldown_secs 不得为负数"));
    }

    @Test
    void commandPolicyCooldownWrongType_reportsIssue() {
        config.createSection("command_policies");
        config.getConfigurationSection("command_policies")
                .createSection("tpbow")
                .set("cooldown_secs", "abc");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: command_policies.tpbow.cooldown_secs 需为数字"));
    }

    @Test
    void commandPolicyAdminOnlyWrongType_reportsIssue() {
        config.createSection("command_policies");
        config.getConfigurationSection("command_policies")
                .createSection("tpbow")
                .set("admin_only", "yes");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: command_policies.tpbow.admin_only 需为布尔值"));
    }

    @Test
    void commandPolicyNotASection_reportsIssue() {
        config.createSection("command_policies").set("tpbow", "string_value");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: command_policies.tpbow 需为对象"));
    }

    // ================================================================
    // EasyBot section
    // ================================================================

    @Test
    void easyBotMissingFile_reportsIssue() {
        provider = name -> switch (name) {
            case "config" -> config;
            case "easybot" -> null;
            case "templates" -> templates;
            case "portals" -> portals;
            default -> null;
        };
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("easybot.yml 未加载"));
    }

    @Test
    void easyBotPlatformEnabledWrongType_reportsIssue() {
        easybot.set("platforms.qq.enabled", "yes");
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("类型错误: easybot.platforms.qq.enabled 需为布尔值"));
    }

    @Test
    void easyBotNegativeHttpTimeout_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addMinimalValidConfig_templates();
        easybot.set("http_connect_timeout_seconds", -1);
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: easybot.http_connect_timeout_seconds 必须为正数"));
    }

    @Test
    void easyBotInvalidGatewayAndTargetValues_reportIssues() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addMinimalValidConfig_templates();
        easybot.set("api_server", "ftp://localhost");
        easybot.set("ws_server", "http://localhost");
        easybot.set("platforms.qq.enabled", true);
        easybot.set("platforms.qq.admin_group", "discord:123");
        easybot.set("platforms.qq.player_group", "123");
        easybot.set("platforms.qq.admin_dm", "qq:");
        easybot.set("api_key", "secret");

        List<String> issues = runValidate();

        assertTrue(issues.contains("格式: easybot.api_server 需为有效的 http/https URL"));
        assertTrue(issues.contains("格式: easybot.ws_server 需为有效的 ws/wss URL"));
        assertTrue(
                issues.contains(
                        "格式: easybot.platforms.qq.admin_group 首段 'discord' 是其它平台名；EasyBot 的 target 首段应为 bot 实例 id（如 'qq' 或 '<平台>_<名称>'）"));
        assertTrue(issues.contains(
                "格式: easybot.platforms.qq.player_group 需为 '<bot_id>:<chatId>' 格式（首段是 EasyBot bot 实例 id）"));
        assertTrue(
                issues.contains("格式: easybot.platforms.qq.admin_dm 需为 '<bot_id>:<chatId>' 格式（首段是 EasyBot bot 实例 id）"));
    }

    @Test
    void easyBotBotIdPrefixedTargets_areAccepted() {
        // EasyBot 0.0.44+ 多机器人：target 首段是 bot 实例 id（不再等于平台名），不得报格式问题
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        easybot.set("platforms.qq.enabled", true);
        easybot.set("platforms.qq.admin_group", "qq-orzmc:group:ABCDEF0123456789");
        easybot.set("platforms.qq.player_group", "qq_orzmc:group:ABCDEF0123456789");
        easybot.set("platforms.qq.admin_dm", "qq_orzmc:user:0123456789ABCDEF");
        easybot.set("api_server", "http://localhost:8080");
        easybot.set("ws_server", "ws://localhost:8080");
        easybot.set("api_key", "secret");

        List<String> issues = runValidate();

        assertTrue(
                issues.stream().noneMatch(issue -> issue.startsWith("格式: easybot.platforms.qq")),
                () -> "bot id 前缀的 target 不应报格式问题，实际: " + issues);
    }

    @Test
    void easyBotTargetRoutingIdTooLong_isReported() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        easybot.set("platforms.qq.enabled", true);
        easybot.set("platforms.qq.admin_group", "a".repeat(33) + ":chat");

        List<String> issues = runValidate();

        assertTrue(issues.contains("格式: easybot.platforms.qq.admin_group 首段不是合法的 bot id（仅字母/数字/下划线/短横，≤32 字符）"));
    }

    @Test
    void easyBotInvalidWebSocketTuning_reportsIssues() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addMinimalValidConfig_templates();
        easybot.set("ws_max_retries", -1);
        easybot.set("ws_base_retry_ms", 5000);
        easybot.set("ws_max_delay_ms", 1000);
        easybot.set("log_throttle_ms", 0);

        List<String> issues = runValidate();

        assertTrue(issues.contains("非法: easybot.ws_max_retries 不得为负数"));
        assertTrue(issues.contains("非法: easybot.ws_max_delay_ms 不得小于 ws_base_retry_ms"));
        assertTrue(issues.contains("非法: easybot.log_throttle_ms 必须为正数"));
    }

    // ================================================================
    // Portals section
    // ================================================================

    @Test
    void portalsMissingFile_reportsIssue() {
        provider = name -> switch (name) {
            case "config" -> config;
            case "bot" -> bot;
            case "templates" -> templates;
            case "portals" -> null;
            default -> null;
        };
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        List<String> issues = runValidate();
        assertTrue(issues.contains("portals.yml 未加载"));
    }

    @Test
    void portalsInvalidCoordinateKey_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        // 用 createSection 逐级构造嵌套结构避免路径问题
        ConfigurationSection ps = portals.createSection("portals");
        ConfigurationSection ts = ps.createSection("example_com");
        ts.set("world:not-an-int:64:0", "Z"); // 坐标非整数 → 触发非法提示
        List<String> issues = runValidate();
        assertTrue(issues.stream().anyMatch(i -> i.startsWith("非法: portals")), "应有 portals 非法提示，实际: " + issues);
    }

    @Test
    void portalsInvalidAxis_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        ConfigurationSection ps = portals.createSection("portals");
        ConfigurationSection ts = ps.createSection("example_com");
        ts.set("world:0:64:0", "Y");
        List<String> issues = runValidate();
        assertTrue(issues.stream().anyMatch(i -> i.contains("轴向取值")), "应报告轴向错误，实际: " + issues);
    }

    // ================================================================
    // Templates section
    // ================================================================

    @Test
    void templatesMissingFile_reportsIssue() {
        provider = name -> switch (name) {
            case "config" -> config;
            case "bot" -> bot;
            case "templates" -> null;
            case "portals" -> portals;
            default -> null;
        };
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        List<String> issues = runValidate();
        assertTrue(issues.contains("templates.yml 未加载"));
    }

    private void addMinimalValidConfig_templatesBase() {
        templates.set("templates.player_join", "x");
        templates.set("templates.player_quit", "x");
        templates.set("templates.player_kick", "x");
        templates.set("templates.coord.scale", 1.0);
        templates.set("templates.coord.precision", 2);
        templates.set("templates.coord.unit_label", "block");
        templates.set("templates.progress_units.rate", "per_sec");
        templates.set("templates.progress_units.eta", "ms");
        templates.set("templates.locale", "zh-CN");

        for (String key : TemplateKeys.ALL) {
            templates.set("templates." + key, "x");
        }

        templates.createSection("styles").createSection("colors");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("success", "#00FF00");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("info", "#0000FF");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("warn", "#FFFF00");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("error", "#FF0000");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("coord", "#00FFFF");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("player", "#FFD700");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("unknown", "#808080");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("tnt_alert", "#FF4500");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("explosion_alert", "#FF6347");
    }

    @Test
    void templatesMissingStyles_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templatesBase();
        templates.set("styles", null);
        List<String> issues = runValidate();
        assertTrue(issues.contains("templates.yml 缺失 styles 配置段"));
    }

    @Test
    void templatesMissingRequiredItems_reportsIssues() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        // minimal templates without all required items（P4b/P5-2：事件正文全部迁语言包 event.* 后不再要求
        // body 存在；以仍要求存在 body 的 command_* 直通壳键验证缺失检测）
        templates.set("templates.coord.scale", 1.0);
        templates.set("templates.coord.precision", 2);
        templates.set("templates.coord.unit_label", "block");
        templates.set("templates.progress_units.rate", "per_sec");
        templates.set("templates.progress_units.eta", "ms");
        templates.set("templates.locale", "zh-CN");
        templates.createSection("styles").createSection("colors");
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("success", "#00FF00");
        List<String> issues = runValidate();
        assertTrue(issues.contains("缺失: templates.command_review_list"));
        assertTrue(issues.contains("缺失: templates.server_load".replace("server_load", "command_output")));
    }

    // ================================================================
    // Styles section
    // ================================================================

    @Test
    void stylesMissingColorsSection_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        templates.getConfigurationSection("styles").set("colors", null);
        List<String> issues = runValidate();
        assertTrue(issues.contains("templates.yml styles 缺失 colors 配置段"));
    }

    @Test
    void stylesInvalidHexColor_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("success", "green");
        List<String> issues = runValidate();
        assertTrue(issues.contains("非法: styles.colors.success 必须为 #RRGGBB"));
    }

    @Test
    void stylesMissingColorKey_reportsIssue() {
        addFullValidConfig_whitelist();
        addFullValidConfig_maintenance();
        addFullValidConfig_tnt();
        addFullValidConfig_geoip();
        addFullValidConfig_commandPolicies();
        addFullValidConfig_bot();
        addMinimalValidConfig_templates();
        templates
                .getConfigurationSection("styles")
                .getConfigurationSection("colors")
                .set("success", null);
        List<String> issues = runValidate();
        assertTrue(issues.contains("缺失: styles.colors.success"));
    }

    // =====================================================================
    // im.yml 校验（评审 C1）
    // =====================================================================

    private void addImPlatform(String id, String[] credKeys) {
        ConfigurationSection p = im.createSection("platforms").createSection(id);
        p.set("enabled", true);
        for (String k : credKeys) {
            p.set(k, "v-" + k);
        }
    }

    private void assertIssue(String fragment) {
        List<String> issues = runValidate();
        assertTrue(issues.stream().anyMatch(s -> s.contains(fragment)), "应产出包含「" + fragment + "」的 im 告警，实际: " + issues);
    }

    private void assertNoImIssue() {
        List<String> issues = runValidate();
        assertTrue(
                issues.stream().noneMatch(s -> s.contains("im.backend") || s.contains("platforms.")),
                "不应有 im 告警，实际: " + issues);
    }

    @Test
    void im_invalidBackend_reports() {
        im.set("backend", "buildin"); // 拼错
        assertIssue("im.backend");
    }

    @Test
    void im_validBackend_noIssue() {
        im.set("backend", "builtin");
        im.set("platforms", null);
        assertNoImIssue();
    }

    @Test
    void im_enabledPlatform_missingCredential_reports() {
        im.set("backend", "builtin");
        ConfigurationSection telegram = im.createSection("platforms").createSection("telegram");
        telegram.set("enabled", true);
        telegram.set("tokne", "xxx"); // 凭据键拼错 → token 缺失
        assertIssue("platforms.telegram.token");
    }

    @Test
    void im_enabledPlatform_withCredential_noIssue() {
        im.set("backend", "builtin");
        addImPlatform("discord", new String[] {"token"});
        assertNoImIssue();
    }

    @Test
    void im_disabledPlatform_missingCredential_noIssue() {
        im.set("backend", "builtin");
        im.createSection("platforms").createSection("qq"); // 未 enabled 不校验凭据
        assertNoImIssue();
    }

    @Test
    void im_proxyPortOutOfRange_reports() {
        im.set("backend", "builtin");
        ConfigurationSection proxy = im.createSection("proxy");
        proxy.set("enabled", true);
        proxy.set("host", "127.0.0.1");
        proxy.set("port", 99999);
        assertIssue("proxy.port");
    }

    // ================================================================
    // guide_book（运行时数据文件：类型 + 解析器同口径上报）
    // ================================================================

    @Test
    void guideBook_invalidTypesAndMarkup_reportIssuesWithLocation() {
        guideBook.set("enable", "yes");
        guideBook.set("title", 42);
        guideBook.set("pages", List.of(List.of("**未闭合")));

        List<String> issues = runValidate();

        assertTrue(issues.contains("类型错误: guide_book.enable 需为布尔值"), "实际问题: " + issues);
        assertTrue(issues.contains("类型错误: guide_book.title 需为字符串"), "实际问题: " + issues);
        assertTrue(
                issues.stream().anyMatch(i -> i.startsWith("guide_book.yml: 第 1 页第 1 行")),
                "解析器 issue 应带页号/行号: " + issues);
    }

    @Test
    void guideBook_validConfig_reportsNothing() {
        guideBook.set("pages", List.of(List.of("**标题**", "[链接](https://example.com)")));

        List<String> issues = runValidate();

        assertFalse(issues.stream().anyMatch(i -> i.startsWith("guide_book")), "实际问题: " + issues);
    }
}
