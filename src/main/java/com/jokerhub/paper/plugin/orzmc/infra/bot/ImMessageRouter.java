package com.jokerhub.paper.plugin.orzmc.infra.bot;

import com.jokerhub.paper.plugin.orzmc.core.bot.MessageEnvelope.TargetType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * IM 消息路由（出站目标解析，纯逻辑、driver 无关）。
 *
 * <p>由 {@link OrzEasyBot}（EasyBotDriver）与未来的 BuiltinDriver 共用：
 * <ul>
 *   <li>{@code PUBLIC} → 各启用会话的 {@code player_group}（空降级 {@code admin_group}）</li>
 *   <li>{@code PRIVATE} → 各启用会话的 {@code admin_dm}（空则跳过）</li>
 * </ul>
 * 目标输出为可直接投递的目标字符串（与来源会话标识同构）；遍历保持入参顺序。</p>
 */
public final class ImMessageRouter {

    private ImMessageRouter() {}

    /** 解析某目标类型对应的全部目标；未启用会话一律排除。 */
    public static List<String> resolveTargets(TargetType targetType, Collection<ImConversation> conversations) {
        if (targetType == null || conversations == null) {
            return List.of();
        }
        return switch (targetType) {
            case PUBLIC -> publicTargets(conversations);
            case PRIVATE -> privateTargets(conversations);
        };
    }

    /** PUBLIC 目标：各启用会话 playerGroup 优先、空降级 adminGroup。 */
    public static List<String> publicTargets(Collection<ImConversation> conversations) {
        List<String> targets = new ArrayList<>();
        for (ImConversation conv : conversations) {
            if (!conv.enabled()) {
                continue;
            }
            String target = conv.publicTarget();
            if (target != null && !target.isEmpty()) {
                targets.add(target);
            }
        }
        return targets;
    }

    /** PRIVATE 目标：各启用会话 adminDm（空跳过）。 */
    public static List<String> privateTargets(Collection<ImConversation> conversations) {
        List<String> targets = new ArrayList<>();
        for (ImConversation conv : conversations) {
            if (!conv.enabled()) {
                continue;
            }
            String target = conv.adminDm();
            if (target != null && !target.isEmpty()) {
                targets.add(target);
            }
        }
        return targets;
    }

    /**
     * 入站会话门槛（fail-closed）：仅来源会话 ∈ {adminGroup, playerGroup, adminDm} 且该会话启用才放行。
     *
     * <p>BuiltinDriver（im_bindings.yml）用本重载：target 与会话值都是平台原生标识（{@code group:<chatId>}），
     * 直接逐字相等。</p>
     */
    public static boolean isInboundAllowed(ImConversation conversation, String target) {
        return isInboundAllowed(conversation, target, null);
    }

    /**
     * 入站会话门槛（EasyBotDriver）：target 形如 {@code <routingId>:<chatId>}。
     *
     * <p>{@code routingId} 是 **bot 实例 id**（EasyBot 0.0.44+ 多机器人路由身份，RFC-0002），
     * 不再是 transport 平台名；单实例部署时 {@code id == platform}，老配置不受影响。</p>
     *
     * <p>配置值与事件 target 的匹配规则（chatId 部分必须逐字节相等）：</p>
     * <ul>
     *   <li>完全相等 → 放行（推荐写法：配置里直接写 bot id）；</li>
     *   <li>配置写成平台名、事件首段是 bot id → 放行。理由：网关对「平台名首段」本来就会自动解析到该平台**唯一**
     *       实例（{@code resolve_target_bot_id}），两种写法在单实例下等价；且事件能送到本插件，说明 API Key 已被
     *       授权该 {@code bot_id × chatId}，回包用事件里的 bot id 不会越权。</li>
     *   <li>首段是另一个 bot id → 拒绝（多实例下两个 bot 是不同会话，不得串用）。</li>
     * </ul>
     */
    public static boolean isInboundAllowed(ImConversation conversation, String target, String platform) {
        if (conversation == null || !conversation.enabled() || target == null) {
            return false;
        }
        return matchesTarget(conversation.adminGroup(), target, platform)
                || matchesTarget(conversation.playerGroup(), target, platform)
                || matchesTarget(conversation.adminDm(), target, platform);
    }

    private static boolean matchesTarget(String configured, String target, String platform) {
        if (configured == null || configured.isEmpty()) {
            return false;
        }
        if (configured.equals(target)) {
            return true;
        }
        int targetColon = target.indexOf(':');
        if (targetColon <= 0) {
            return false;
        }
        String targetChat = target.substring(targetColon); // 含前导冒号
        String targetBot = target.substring(0, targetColon);
        int configuredColon = configured.indexOf(':');
        if (configuredColon <= 0) {
            return false;
        }
        // chatId 大小写敏感（QQ openid 就是大写十六进制）；bot id / 平台名大小写不敏感
        if (!configured.substring(configuredColon).equals(targetChat)) {
            return false;
        }
        String configuredBot = configured.substring(0, configuredColon);
        if (configuredBot.equalsIgnoreCase(targetBot)) {
            return true;
        }
        // 旧写法：配置里写平台名前缀（网关对「平台名首段」按唯一实例解析）
        return platform != null && !platform.isEmpty() && configuredBot.equalsIgnoreCase(platform);
    }
}
