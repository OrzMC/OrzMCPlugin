package com.jokerhub.paper.plugin.orzmc.infra.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jokerhub.paper.plugin.orzmc.core.bot.MessageEnvelope.TargetType;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImMessageRouterTest {

    private static ImConversation conv(boolean enabled, String adminGroup, String playerGroup, String adminDm) {
        return new ImConversation(enabled, adminGroup, playerGroup, adminDm);
    }

    @Test
    void publicTargets_prefersPlayerGroup() {
        List<ImConversation> all = List.of(conv(true, "qq:admin", "qq:player", "qq:dm"));

        assertEquals(List.of("qq:player"), ImMessageRouter.publicTargets(all));
    }

    @Test
    void publicTargets_fallsBackToAdminGroupWhenPlayerEmpty() {
        List<ImConversation> all = List.of(conv(true, "qq:admin", "", "qq:dm"));

        assertEquals(List.of("qq:admin"), ImMessageRouter.publicTargets(all));
    }

    @Test
    void publicTargets_skipsDisabledAndEmptyTargets() {
        List<ImConversation> all = List.of(
                conv(false, "qq:disabled-admin", "qq:disabled-player", "qq:dm"),
                conv(true, "", "", "qq:dm"),
                conv(true, "qq:admin", null, "qq:dm"));

        assertEquals(List.of("qq:admin"), ImMessageRouter.publicTargets(all));
    }

    @Test
    void privateTargets_usesAdminDmOnly() {
        List<ImConversation> all =
                List.of(conv(true, "qq:admin", "qq:player", "qq:dm"), conv(false, "qq:admin2", "qq:player2", "qq:dm2"));

        assertEquals(List.of("qq:dm"), ImMessageRouter.privateTargets(all));
    }

    @Test
    void privateTargets_skipsEmptyAdminDm() {
        List<ImConversation> all = List.of(conv(true, "qq:admin", "", ""));

        assertTrue(ImMessageRouter.privateTargets(all).isEmpty());
    }

    @Test
    void resolveTargets_nullSafe() {
        assertTrue(ImMessageRouter.resolveTargets(null, List.of()).isEmpty());
        assertTrue(ImMessageRouter.resolveTargets(TargetType.PUBLIC, null).isEmpty());
    }

    @Test
    void resolveTargets_routesByTargetType() {
        List<ImConversation> all = List.of(conv(true, "qq:admin", "qq:player", "qq:dm"));

        assertEquals(List.of("qq:player"), ImMessageRouter.resolveTargets(TargetType.PUBLIC, all));
        assertEquals(List.of("qq:dm"), ImMessageRouter.resolveTargets(TargetType.PRIVATE, all));
    }

    @Test
    void iterationOrderPreserved() {
        List<ImConversation> all = List.of(
                conv(true, "a:admin", "a:player", ""),
                conv(true, "b:admin", "b:player", ""),
                conv(true, "c:admin", "", ""));

        assertEquals(List.of("a:player", "b:player", "c:admin"), ImMessageRouter.publicTargets(all));
    }

    @Test
    void isInboundAllowed_onlyWithinEnabledSessionTargets() {
        ImConversation all = conv(true, "qq:admin", "qq:player", "qq:dm");

        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq:admin"));
        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq:player"));
        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq:dm"));
        assertFalse(ImMessageRouter.isInboundAllowed(all, "qq:unknown-chat"));
        assertFalse(ImMessageRouter.isInboundAllowed(all, null));
    }

    @Test
    void isInboundAllowed_disabledOrNullConversationRejects() {
        assertFalse(ImMessageRouter.isInboundAllowed(conv(false, "qq:admin", "", ""), "qq:admin"));
        assertFalse(ImMessageRouter.isInboundAllowed(null, "qq:admin"));
    }

    // ------------------------------------------------- EasyBot 多机器人（bot id 首段）

    @Test
    void isInboundAllowed_acceptsEventBotIdWhenConfiguredBotIdMatches() {
        // 配置写 bot id，事件首段也是同一个 bot id → 放行（推荐形态）
        ImConversation all = conv(true, "qq_orzmc:A57A", "", "qq_orzmc:6BF1");

        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq_orzmc:A57A", "qq"));
        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq_orzmc:6BF1", "qq"));
        assertFalse(ImMessageRouter.isInboundAllowed(all, "qq_other:A57A", "qq"));
    }

    @Test
    void isInboundAllowed_legacyPlatformPrefixConfigStillMatchesBotIdEvent() {
        // 旧配置写平台名（网关对「平台名首段」按唯一实例自动解析）→ 同样放行
        ImConversation all = conv(true, "qq:A57A", "", "");

        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq_orzmc:A57A", "qq"));
        // chatId 必须逐字节相同：不允许拿另一个会话蒙过
        assertFalse(ImMessageRouter.isInboundAllowed(all, "qq_orzmc:OTHER", "qq"));
    }

    @Test
    void isInboundAllowed_chatIdIsCaseSensitiveButRoutingIdIsNot() {
        ImConversation all = conv(true, "qq_orzmc:AbCd", "", "");

        assertTrue(ImMessageRouter.isInboundAllowed(all, "QQ_ORZMC:AbCd", "qq"));
        assertFalse(ImMessageRouter.isInboundAllowed(all, "qq_orzmc:abcd", "qq"));
    }

    @Test
    void isInboundAllowed_withoutPlatform_fallsBackToExactMatchOnly() {
        // builtin 路径（无平台参数）：不做「平台名 ↔ bot id」等价，避免跨启用面
        ImConversation all = conv(true, "qq:A57A", "", "");

        assertTrue(ImMessageRouter.isInboundAllowed(all, "qq:A57A"));
        assertFalse(ImMessageRouter.isInboundAllowed(all, "qq_orzmc:A57A"));
    }
}
