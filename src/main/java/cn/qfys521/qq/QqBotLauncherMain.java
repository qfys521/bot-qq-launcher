package cn.qfys521.qq;

import cn.qfys521.qq.compat.UserIdCompatLayer;
import org.apache.log4j.ConsoleAppender;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.apache.log4j.PatternLayout;
import org.slf4j.LoggerFactory;

/**
 * QQ 频道小明启动器入口。
 *
 * <pre>
 * 用法：
 *   java -jar bot-qq-launcher-all.jar
 * </pre>
 *
 * @author qfys521
 */
public class QqBotLauncherMain {

    private static final org.slf4j.Logger log = LoggerFactory.getLogger("QqBotLauncher");

    static {
        // 强制配置 Log4j 控制台输出，先清除已有 appender 避免重复
        Logger.getRootLogger().removeAllAppenders();
        ConsoleAppender appender = new ConsoleAppender();
        appender.setTarget(ConsoleAppender.SYSTEM_OUT);
        appender.setLayout(new PatternLayout("[%p] %d{HH:mm:ss} %c - %m%n"));
        appender.setThreshold(Level.INFO);
        appender.activateOptions();
        Logger.getRootLogger().addAppender(appender);
    }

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
            // 启动前注册管理员监听器（需在 ENABLING 状态）
            launcher.preStart();
            launcher.start();

            // 启动后：恢复管理员 + 生成 Token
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
