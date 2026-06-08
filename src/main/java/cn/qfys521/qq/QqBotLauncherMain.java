package cn.qfys521.qq;

import cn.qfys521.qq.compat.UserIdCompatLayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * QQ 频道小明启动器入口。
 *
 * <pre>
 * 用法：
 *   java -jar bot-qq-launcher-all.jar
 *
 * 首次启动会进入交互式配置向导，生成 bot-config.json。
 * 之后每次启动会自动读取配置并连接 QQ 开放平台。
 * </pre>
 *
 * <h3>管理员注册</h3>
 * <p>
 * 启动时不会预设管理员，而是在控制台输出一个一次性注册 Token。
 * 在 QQ 频道中对 Bot 私信发送 {@code /admin <token>} 即可注册为管理员。
 * </p>
 *
 * @author qfys521
 */
public class QqBotLauncherMain {

    private static final Logger log = LoggerFactory.getLogger("QqBotLauncher");

    public static void main(String[] args) {
        System.out.println();
        System.out.println("╔════════════════════════════════════╗");
        System.out.println("║   XiaoMingBot - QQ 频道启动器      ║");
        System.out.println("║   v5.0.0                           ║");
        System.out.println("╚════════════════════════════════════╝");
        System.out.println();

        QqBotLauncherImpl launcher = new QqBotLauncherImpl();

        // 注册关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println();
            log.info("正在关闭……");
            launcher.stop();
        }));

        if (!launcher.launch()) {
            System.err.println("❌ 启动失败或需要首次配置，请重新运行");
            System.exit(0);
        }

        try {
            launcher.start();

            // 启动后初始化：注册管理员监听器 + 生成 Token
            launcher.postStart();

            // 显示兼容层状态
            UserIdCompatLayer compat = launcher.getUserIdCompat();
            log.info("用户 ID 兼容层已就绪，当前已注册 {} 个用户映射", compat.getUserCount());

            log.info("QQ 频道小明已启动！按 Ctrl+C 退出");

            // 保持主线程存活
            Thread.currentThread().join();

        } catch (InterruptedException e) {
            log.info("正在退出……");
        } catch (Exception e) {
            log.error("运行异常: {}", e.getMessage(), e);
            System.exit(1);
        }
    }
}
