package cn.qfys521.qq;

import cn.chuanwise.toolkit.preservable.loader.FileLoader;
import cn.chuanwise.toolkit.serialize.json.JacksonSerializer;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.bot.XiaoMingBotImpl;
import cn.chuanwise.xiaoming.launcher.XiaoMingLauncher;
import cn.qfys521.qq.compat.UserIdCompatLayer;
import cn.qfys521.qq.config.QqBotAccountInfo;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Objects;
import java.util.Scanner;

/**
 * QQ 频道小明启动器。
 * <p>
 * 参考 simple-elder-xiaoming-launcher 的模式，使用 overflow-core 的 BotBuilder 方式构建。
 * </p>
 *
 * <h3>配置流程</h3>
 * <ol>
 *   <li>读取 bot-config.json → {@link QqBotAccountInfo}</li>
 *   <li>如果配置缺失，进入交互式首次配置</li>
 *   <li>创建 XiaoMingBot 实例并启动</li>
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

        log.info("加载 QQ 频道机器人配置成功");
        log.info("  AppID:  {}", botAccount.getAppid());
        log.info("  管理员: {}", botAccount.getAdminId());
        log.info("  沙箱:   {}", botAccount.isSandbox() ? "是" : "否");

        return initializeBot();
    }

    // ==================== 首次配置 ====================

    private void onFirstInit() {
        log.warn("╔══════════════════════════════════════════╗");
        log.warn("║  欢迎使用 QQ 频道小明机器人！            ║");
        log.warn("║  这是你初次启动，请完成以下配置：        ║");
        log.warn("╚══════════════════════════════════════════╝");

        if (botAccount == null) {
            botAccount = new QqBotAccountInfo();
        }

        // 1. AppID
        log.info("请输入 QQ 开放平台 AppID:");
        botAccount.setAppid(scanner.nextLine().trim());

        // 2. Token
        log.info("请输入 QQ 开放平台 Token:");
        botAccount.setToken(scanner.nextLine().trim());

        // 3. Secret（可选）
        log.info("请输入 QQ 开放平台 Secret（V2 群聊需要，直接回车跳过）:");
        String secret = scanner.nextLine().trim();
        if (!secret.isEmpty()) {
            botAccount.setSecret(secret);
        }

        // 4. 管理员 QQ 号
        log.info("请输入管理员 QQ 号:");
        try {
            botAccount.setAdminId(Long.parseLong(scanner.nextLine().trim()));
        } catch (NumberFormatException e) {
            log.error("无效的 QQ 号，设为默认值 0");
            botAccount.setAdminId(0L);
        }

        // 5. 沙箱环境
        log.info("是否使用沙箱环境？(y/n，默认 n):");
        botAccount.setSandbox("y".equalsIgnoreCase(scanner.nextLine().trim()));

        botAccount.saveOrFail();
        log.info("══════════════════════════════════════");
        log.info("配置已保存到 bot-config.json！");
        log.info("请重新启动机器人。");
        log.info("══════════════════════════════════════");
    }

    // ==================== 机器人初始化 ====================

    @SuppressWarnings("unchecked")
    private boolean initializeBot() {
        // 初始化用户 ID 兼容层
        userIdCompat = fileLoader.loadOrSupply(
                UserIdCompatLayer.class,
                new File("user-id-mapping.json"),
                UserIdCompatLayer::new);

        // 创建假 Mirai Bot（QQ 频道不需要真实 Mirai）
        long botId;
        try {
            botId = Long.parseLong(botAccount.getAppid());
        } catch (NumberFormatException e) {
            botId = 2024000000L;  // 无法解析时使用固定 ID
        }

        final long finalBotId = botId;
        net.mamoe.mirai.Bot fakeBot = (net.mamoe.mirai.Bot) Proxy.newProxyInstance(
                net.mamoe.mirai.Bot.class.getClassLoader(),
                new Class<?>[]{net.mamoe.mirai.Bot.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getId":    return finalBotId;
                        case "isOnline": return true;
                        case "getNick":  return "QQ频道机器人-" + botAccount.getAppid();
                        case "getFriends": return Collections.emptyList();
                        case "getGroups":  return Collections.emptyList();
                        case "getFriend":  return null;
                        case "getGroup":   return null;
                        case "login":      return null;
                        case "close":      return null;
                        default:
                            Class<?> rt = method.getReturnType();
                            if (rt == boolean.class) return false;
                            if (rt == long.class)   return 0L;
                            if (rt == int.class)    return 0;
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

    // ==================== 生命周期 ====================

    @Override
    public void stop() {
        if (xiaoMingBot != null) {
            xiaoMingBot.stop();
        }
        // 保存用户 ID 映射
        if (userIdCompat != null) {
            userIdCompat.saveOrFail();
            log.info("已保存 {} 个用户 ID 映射", userIdCompat.getUserCount());
        }
    }
}
