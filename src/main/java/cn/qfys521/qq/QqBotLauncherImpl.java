package cn.qfys521.qq;

import cn.chuanwise.toolkit.preservable.loader.FileLoader;
import cn.chuanwise.toolkit.serialize.json.JacksonSerializer;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.bot.XiaoMingBotImpl;
import cn.chuanwise.xiaoming.launcher.XiaoMingLauncher;
import cn.qfys521.qq.compat.AdminRegistrar;
import cn.qfys521.qq.compat.UserIdCompatLayer;
import cn.qfys521.qq.config.QqBotAccountInfo;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Scanner;

/**
 * QQ 频道小明启动器。
 * <p>
 * 参考 simple-elder-xiaoming-launcher 的模式构建。
 * </p>
 *
 * <h3>管理员注册流程</h3>
 * <ol>
 *   <li>启动时不预设管理员</li>
 *   <li>生成一次性注册 Token 并在控制台醒目输出</li>
 *   <li>用户通过 QQ 频道私信发送 {@code /admin <token>} 注册为管理员</li>
 *   <li>管理员 ID 持久化到 bot-config.json</li>
 *   <li>Token 使用后立即失效</li>
 * </ol>
 *
 * @author qfys521
 */
@Getter
@Setter
public class QqBotLauncherImpl implements XiaoMingLauncher {

    private static final Logger log = LoggerFactory.getLogger("QqBotLauncher");

    private final FileLoader fileLoader = new FileLoader(new JacksonSerializer());
    private final Scanner scanner = new Scanner(System.in);
    private XiaoMingBot xiaoMingBot;
    private UserIdCompatLayer userIdCompat;
    private AdminRegistrar adminRegistrar;

    /** 从 bot-config.json 加载的账号配置 */
    private QqBotAccountInfo botAccount =
            fileLoader.loadOrSupply(QqBotAccountInfo.class, new File("bot-config.json"), QqBotAccountInfo::new);

    @Override
    public Logger getLogger() {
        return log;
    }

    // ==================== 启动流程 ====================

    @Override
    public boolean launch() {
        try {
            return loadBotAccount();
        } catch (Exception e) {
            log.error("启动失败: {}", e.getMessage(), e);
            return false;
        }
    }

    private boolean loadBotAccount() {
        if (botAccount == null || botAccount.getAppid() == null || botAccount.getToken() == null) {
            onFirstInit();
            return false;
        }

        log.info("QQ 频道机器人配置加载成功");
        log.info("  AppID:  {}", botAccount.getAppid());
        log.info("  沙箱:   {}", botAccount.isSandbox() ? "是" : "否");
        log.info("  已有管理员: {} 位", botAccount.getAdminIds().size());

        return initializeBot();
    }

    // ==================== 首次配置 ====================

    private void onFirstInit() {
        // 使用 System.out 而非 log，确保在 fat JAR 中用户能看到交互提示
        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║  欢迎使用 QQ 频道小明机器人！            ║");
        System.out.println("║  这是你初次启动，请完成以下配置：        ║");
        System.out.println("╚══════════════════════════════════════════╝");
        System.out.println();

        if (botAccount == null) {
            botAccount = new QqBotAccountInfo();
        }

        // 1. AppID
        System.out.print("请输入 QQ 开放平台 AppID: ");
        System.out.flush();
        botAccount.setAppid(scanner.nextLine().trim());

        // 2. Token
        System.out.print("请输入 QQ 开放平台 Token: ");
        System.out.flush();
        botAccount.setToken(scanner.nextLine().trim());

        // 3. Secret（可选）
        System.out.print("请输入 QQ 开放平台 Secret（V2 群聊需要，直接回车跳过）: ");
        System.out.flush();
        String secret = scanner.nextLine().trim();
        if (!secret.isEmpty()) {
            botAccount.setSecret(secret);
        }

        // 4. 沙箱环境
        System.out.print("是否使用沙箱环境？(y/n，默认 n): ");
        System.out.flush();
        botAccount.setSandbox("y".equalsIgnoreCase(scanner.nextLine().trim()));

        botAccount.saveOrFail();

        System.out.println();
        System.out.println("══════════════════════════════════════");
        System.out.println("配置已保存到 bot-config.json！");
        System.out.println("启动后将在控制台显示管理员注册 Token。");
        System.out.println("请重新启动机器人。");
        System.out.println("══════════════════════════════════════");
    }

    // ==================== 机器人初始化 ====================

    @SuppressWarnings("unchecked")
    private boolean initializeBot() {
        // 初始化用户 ID 兼容层
        userIdCompat = fileLoader.loadOrSupply(
                UserIdCompatLayer.class,
                new File("user-id-mapping.json"),
                UserIdCompatLayer::new);

        // 初始化管理员注册器
        adminRegistrar = fileLoader.loadOrSupply(
                AdminRegistrar.class,
                new File("admin-registry.json"),
                AdminRegistrar::new);

        // 创建假 Mirai Bot（QQ 频道不需要真实 Mirai）
        long botId;
        try {
            botId = Long.parseLong(botAccount.getAppid());
        } catch (NumberFormatException e) {
            botId = 2024000000L;
        }

        final long finalBotId = botId;

        // 空壳 EventChannel — 不需要真正处理 Mirai 事件
        final Object fakeEventChannel = Proxy.newProxyInstance(
                net.mamoe.mirai.event.EventChannel.class.getClassLoader(),
                new Class<?>[]{net.mamoe.mirai.event.EventChannel.class},
                (p, m, a) -> null  // registerListenerHost 等全部返回 null
        );

        net.mamoe.mirai.Bot fakeBot = (net.mamoe.mirai.Bot) Proxy.newProxyInstance(
                net.mamoe.mirai.Bot.class.getClassLoader(),
                new Class<?>[]{net.mamoe.mirai.Bot.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getId":        return finalBotId;
                        case "isOnline":     return true;
                        case "getNick":      return "QQ频道机器人-" + botAccount.getAppid();
                        case "getFriends":   return Collections.emptyList();
                        case "getGroups":    return Collections.emptyList();
                        case "getFriend":    return null;
                        case "getGroup":     return null;
                        case "getAsFriend":  return null;
                        case "getEventChannel": return fakeEventChannel;
                        case "login":        return null;
                        case "close":        return null;
                        default:
                            Class<?> rt = method.getReturnType();
                            if (rt == boolean.class) return false;
                            if (rt == long.class)    return 0L;
                            if (rt == int.class)     return 0;
                            return null;
                    }
                });

        try {
            xiaoMingBot = new XiaoMingBotImpl(fakeBot);
            return true;
        } catch (Exception e) {
            log.error("创建 XiaoMingBot 失败: {}", e.getMessage(), e);
            return false;
        }
    }

    // ==================== 启动后初始化 ====================

    /**
     * 在 Bot 启动后调用，设置管理员注册监听器并生成 Token。
     */
    public void postStart() {
        // 同步已有管理员到 AccountManager
        for (Long adminId : adminRegistrar.getAdminIds()) {
            xiaoMingBot.getAccountManager()
                    .createAccount(adminId)
                    .setAdministrator(true);
        }

        // 生成新的管理员注册 Token（已有管理员时仍可生成，用于新增管理员）
        if (adminRegistrar.getActiveToken() == null) {
            adminRegistrar.generateToken();
        }

        // 注册事件监听器
        adminRegistrar.registerListener(xiaoMingBot);

        // 输出 Token
        adminRegistrar.printTokenBanner();

        // 恢复已有管理员的 AccountManager 标记
        if (adminRegistrar.hasAdmin()) {
            log.info("已有管理员: {}", adminRegistrar.getAdminIds());
        }
    }

    // ==================== 生命周期 ====================

    @Override
    public void stop() {
        if (xiaoMingBot != null) {
            xiaoMingBot.stop();
        }
        if (userIdCompat != null) {
            userIdCompat.saveOrFail();
            log.info("已保存 {} 个用户 ID 映射", userIdCompat.getUserCount());
        }
        if (adminRegistrar != null) {
            adminRegistrar.saveOrFail();
            log.info("已保存管理员注册信息");
        }
    }
}
