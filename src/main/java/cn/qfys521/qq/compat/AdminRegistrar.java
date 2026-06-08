package cn.qfys521.qq.compat;

import cn.chuanwise.toolkit.preservable.AbstractPreservable;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.contact.message.Message;
import cn.chuanwise.xiaoming.event.MessageEvent;
import cn.chuanwise.xiaoming.listener.ListenerPriority;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 管理员注册器。
 * <p>
 * 启动时不预设管理员，而是生成一个一次性注册 Token。
 * 当用户通过私信向 Bot 发送 {@code /admin <token>} 命令时，
 * 该用户被自动标记为管理员并持久化。
 * </p>
 *
 * <h3>安全设计</h3>
 * <ul>
 *   <li>Token 由 {@link SecureRandom} 生成，12 位十六进制，足够安全</li>
 *   <li>一旦有用户成功注册为管理员，Token 立即失效</li>
 *   <li>已验证的管理员 ID 持久化到 bot-config.json 中，重启后保持</li>
 *   <li>Token 仅在启动日志中输出一次，不会记录到文件</li>
 * </ul>
 *
 * @author qfys521
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class AdminRegistrar extends AbstractPreservable {

    private static final Logger LOGGER = LoggerFactory.getLogger("AdminRegistrar");

    /** 管理员注册命令前缀 */
    public static final String ADMIN_COMMAND = "/admin";

    /** 已注册的管理员 ID 集合 */
    private Set<Long> adminIds = new LinkedHashSet<>();

    /** 当前有效的注册 Token（null 表示已使用或未生成） */
    private transient String activeToken;

    /** 是否至少有一个管理员 */
    public boolean hasAdmin() {
        return adminIds != null && !adminIds.isEmpty();
    }

    // ==================== Token 管理 ====================

    /**
     * 生成新的管理员注册 Token。
     * 每次启动时调用。如果已有管理员，可以跳过生成。
     *
     * @return 生成的 Token
     */
    public String generateToken() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[8];
        random.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(16);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        this.activeToken = sb.toString();
        return activeToken;
    }

    /**
     * 消耗当前 Token（使其失效）。
     */
    public void consumeToken() {
        this.activeToken = null;
    }

    /**
     * 验证 Token 是否匹配。
     */
    public boolean verifyToken(String input) {
        return activeToken != null && activeToken.equals(input);
    }

    // ==================== 管理员管理 ====================

    /**
     * 添加管理员并持久化。
     *
     * @param userId 用户内部 long ID
     * @return 是否成功添加（重复添加返回 false）
     */
    public boolean addAdmin(long userId) {
        if (adminIds == null) {
            adminIds = new LinkedHashSet<>();
        }
        boolean added = adminIds.add(userId);
        if (added) {
            saveOrFail();
            LOGGER.info("管理员 {} 已添加并持久化", userId);
        }
        return added;
    }

    /**
     * 检查用户是否为管理员。
     */
    public boolean isAdmin(long userId) {
        return adminIds != null && adminIds.contains(userId);
    }

    /**
     * 获取只读管理员列表。
     */
    public Set<Long> getAdminIds() {
        return adminIds == null ? Collections.emptySet() : Collections.unmodifiableSet(adminIds);
    }

    // ==================== 事件监听 ====================

    /**
     * 在 XiaoMingBot 的事件系统中注册监听器。
     * 拦截所有消息，检查是否匹配 {@code /admin <token>} 命令。
     *
     * @param bot XiaoMingBot 实例
     */
    @SuppressWarnings("unchecked")
    public void registerListener(XiaoMingBot bot) {
        bot.getEventManager().registerListener(
                MessageEvent.class,
                ListenerPriority.HIGH,
                false,
                event -> {
                    if (activeToken == null) return; // Token 已使用，不再处理
                    Message message = event.getMessage();
                    if (message == null) return;

                    String content = message.serialize();
                    if (content == null || !content.startsWith(ADMIN_COMMAND)) return;

                    handleAdminCommand(event, content);
                },
                null  // plugin = null 表示内核监听器
        );

        LOGGER.info("管理员注册监听器已就绪");
    }

    private void handleAdminCommand(MessageEvent event, String content) {
        // 解析 /admin <token>
        String[] parts = content.trim().split("\\s+", 2);
        if (parts.length < 2) {
            // 缺少 token，不提示（避免泄露）
            return;
        }

        String token = parts[1].trim();
        if (!verifyToken(token)) {
            LOGGER.debug("收到无效的管理员注册 Token 尝试");
            return;
        }

        // Token 验证通过
        long userCode = event.getUser().getCode();
        if (addAdmin(userCode)) {
            consumeToken();
            LOGGER.info("══════════════════════════════════════");
            LOGGER.info("用户 {} 已通过 Token 注册为管理员！", userCode);
            LOGGER.info("Token 已失效。");
            LOGGER.info("══════════════════════════════════════");

            // 设置账户管理员标记
            event.getUser().getXiaoMingBot().getAccountManager()
                    .createAccount(userCode)
                    .setAdministrator(true);

            // 回复确认
            try {
                event.getUser().sendMessage("✅ 你已被设置为小明管理员！");
            } catch (Exception ignored) {}
        }
    }

    // ==================== 输出 ====================

    /**
     * 在控制台醒目地输出注册 Token 和命令格式。
     */
    public void printTokenBanner() {
        if (activeToken == null) {
            if (hasAdmin()) {
                LOGGER.info("已有 {} 位管理员，无需注册 Token", adminIds.size());
            }
            return;
        }

        // 使用 System.out 确保在 fat JAR 中用户一定能看到
        System.out.println("╔══════════════════════════════════════════════════╗");
        System.out.println("║           🔑 管理员注册 Token                    ║");
        System.out.println("║                                                  ║");
        System.out.println("║  请在 QQ 频道中对 Bot 私信发送以下命令以        ║");
        System.out.println("║  注册为管理员：                                  ║");
        System.out.println("║                                                  ║");
        System.out.println("║    /admin " + activeToken);
        System.out.println("║                                                  ║");
        System.out.println("║  ⚠ 此 Token 仅显示一次，请立即使用！            ║");
        System.out.println("║  ⚠ 使用后 Token 立即失效                        ║");
        System.out.println("╚══════════════════════════════════════════════════╝");
        System.out.flush();
    }

    private static String padRight(String s, int n) {
        return String.format("%-" + n + "s", s);
    }
}
