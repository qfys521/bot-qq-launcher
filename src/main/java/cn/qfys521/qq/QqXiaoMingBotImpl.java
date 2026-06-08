package cn.qfys521.qq;

import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.bot.XiaoMingBotImpl;
import cn.chuanwise.xiaoming.event.XiaoMingStopEvent;
import cn.chuanwise.xiaoming.exception.XiaoMingInitializeException;
import cn.chuanwise.xiaoming.exception.XiaoMingRuntimeException;
import cn.qfys521.qq.compat.UserIdCompatLayer;
import io.github.kloping.qqbot.Starter;
import io.github.kloping.qqbot.api.Intents;
import io.github.kloping.qqbot.api.message.MessageEvent;
import io.github.kloping.qqbot.entities.ex.PlainText;
import io.github.kloping.qqbot.entities.ex.msg.MessageChain;
import io.github.kloping.qqbot.impl.ListenerHost;
import net.mamoe.mirai.Bot;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

/**
 * QQ 频道小明 Bot 实现。
 * 集成 qqpd-bot-java {@link Starter}，将 QQ 事件桥接到小明交互器系统。
 */
public class QqXiaoMingBotImpl extends XiaoMingBotImpl {

    private final String appid;
    private final String token;
    private final String secret;
    private final String connectMode;
    private final int webhookPort;
    private final String webhookPath;
    private final boolean sandbox;

    private Starter starter;
    private UserIdCompatLayer userIdCompat;
    private Runnable initCallback;

    public QqXiaoMingBotImpl(Bot fakeBot, String appid, String token, String secret,
                              String connectMode, int webhookPort, String webhookPath,
                              boolean sandbox, UserIdCompatLayer userIdCompat) {
        super(fakeBot);
        this.appid = appid;
        this.token = token;
        this.secret = secret;
        this.connectMode = connectMode;
        this.webhookPort = webhookPort;
        this.webhookPath = webhookPath;
        this.sandbox = sandbox;
        this.userIdCompat = userIdCompat;
    }

    @Override
    public void start() {
        setStatus(Status.ENABLING);
        printBanner();
        getLogger().info("正在启动 QQ 频道小明 (appid={}, mode={})...", appid, connectMode);

        // 1. 初始化小明框架
        initQqMode();

        // 2. 创建 QQ 频道连接
        starter = createStarter();
        starter.run();

        // 3. 注册事件桥接
        starter.registerListenerHost(new QqEventBridge());

        getLogger().info("QQ 频道连接已建立 ({} 模式)", "webhook".equals(connectMode) ? "Webhook" : "WebSocket");
        setStatus(Status.ENABLED);
        getLogger().info("QQ 频道小明启动完成！");
    }

    @Override
    public synchronized void stop() {
        if (isDisabled()) return;

        XiaoMingStopEvent event = new XiaoMingStopEvent();
        getEventManager().callEvent(event);
        if (event.isCancelled()) return;

        getFileSaver().readyToSave(getAccountManager());
        getFileSaver().readyToSave(getGroupInformationManager());
        getFileSaver().readyToSave(getConfiguration());
        getFileSaver().readyToSave(getStatistician());
        setStatus(Status.DISABLING);

        getLogger().info("正在卸载所有插件");
        try {
            getPluginManager().getPluginHandlers().forEach(h -> getPluginManager().unloadPlugin(h));
        } catch (Exception e) {
            getLogger().error("卸载插件时出现异常", e);
        }
        getStatistician().onClose();
        getScheduler().stopNow();
        setStatus(Status.DISABLED);
        getLogger().info("QQ 频道小明已关闭");
    }

    // ==================== Starter ====================

    private Starter createStarter() {
        Starter s = new Starter(appid, token, secret);

        if (sandbox) {
            s.net = Starter.SANDBOX_NET_MAIN;
        }

        // 公域+群聊 intents（PUBLIC_GUILD_MESSAGES + GROUP_INTENTS 等）
        s.getConfig().setCode(Intents.PUBLIC_GROUP_INTENTS.getCode());

        if ("webhook".equals(connectMode)) {
            s.getConfig().setWebhookport(webhookPort);
            if (webhookPath != null && !webhookPath.isEmpty()) {
                s.getConfig().setWebhookpath(webhookPath);
            }
            getLogger().info("Webhook 模式: 端口={}, 路径={}", webhookPort,
                    s.getConfig().getWebhookpath());
        }

        return s;
    }

    // ==================== 初始化 ====================

    protected void initQqMode() {
        makeDirectories();
        load();

        // 替换 Mirai 依赖的管理器为 QQ 频道适配器
        setContactManager(new cn.qfys521.qq.adapter.QqContactManager(this));
        setAccountManager(new cn.qfys521.qq.adapter.QqAccountManager(this));

        registerCoreModules();
        try {
            getPluginManager().initialize();
        } catch (Throwable t) {
            getLogger().error("加载插件时出现异常", t);
        }
        if (initCallback != null) initCallback.run();
    }

    public void onInit(Runnable callback) { this.initCallback = callback; }

    void makeDirectories() {
        setConfigurationDirectory(new File(getWorkingDirectory(), "configurations"));
        setReportDirectory(new File(getWorkingDirectory(), "reports"));
        setLogDirectory(new File(getWorkingDirectory(), "logs"));
        setPluginDirectory(new File(getWorkingDirectory(), "plugins"));
        setResourceDirectory(new File(getWorkingDirectory(), "resources"));
        for (File dir : new File[]{
                getConfigurationDirectory(), getPluginDirectory(),
                getResourceDirectory(), getReportDirectory(), getLogDirectory()
        }) {
            if (!dir.isDirectory() && !dir.mkdirs())
                throw new XiaoMingInitializeException("无法创建目录：" + dir.getAbsolutePath());
        }
    }

    void registerCoreModules() {
        cn.chuanwise.xiaoming.interactor.InteractorManager im = getInteractorManager();
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.PluginInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.ReceptionistInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.ResourceInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.AccountInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.CoreInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.ConfigurationInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.GroupInformationInteractors(), null);
        im.registerInteractors(new cn.chuanwise.xiaoming.interactor.interactors.PermissionInteractors(), null);
        getEventManager().registerListeners(getReceptionistManager(), null);
        getEventManager().registerListeners(new cn.chuanwise.xiaoming.listener.CoreListeners(), null);
    }

    // ==================== QQ 事件桥接 ====================

    private class QqEventBridge extends ListenerHost {

        /** 捕获所有 MessageEvent（频道、私信、V2 单聊/群聊等） */
        @ListenerHost.EventReceiver
        public void onMessage(MessageEvent event) {
            try {
                String content = extractText(event);
                if (content.isEmpty()) return;

                String qqUserId = getSenderId(event);
                long internalId = userIdCompat.getOrCreateLongId(qqUserId);

                cn.chuanwise.xiaoming.event.MessageEvent msgEvent =
                        createXmEvent(event, internalId, qqUserId, content);
                if (msgEvent == null) return;

                QqXiaoMingBotImpl.this.getContactManager().onNextMessageEvent(msgEvent);
                QqXiaoMingBotImpl.this.getStatistician().increaseCallNumber();
                QqXiaoMingBotImpl.this.getScheduler().run(
                        new QqReceptionTask(msgEvent.getUser(), msgEvent.getMessage()));

            } catch (Exception ex) {
                getLogger().error("处理 QQ 消息时出错", ex);
            }
        }

        @Override public boolean handleException(Throwable e) {
            getLogger().error("QQ 事件异常", e);
            return false;
        }
    }

    private cn.chuanwise.xiaoming.event.MessageEvent createXmEvent(
            Object qqEvent, long internalId, String qqUserId, String content) {
        QqUser user = new QqUser(this, internalId, qqUserId, qqEvent);
        QqMessage msg = new QqMessage(this, content, qqEvent);
        return new cn.chuanwise.xiaoming.event.MessageEvent(user, msg);
    }

    private String extractText(Object event) {
        try {
            // 尝试 getMessage() 获取 MessageChain（V2 事件可能没有）
            Method gm = null;
            try {
                gm = event.getClass().getMethod("getMessage");
            } catch (NoSuchMethodException e) {
                // V2 事件用 getContent()
                try {
                    Method gcm = event.getClass().getMethod("getContent");
                    Object c = gcm.invoke(event);
                    return c != null ? c.toString().trim() : "";
                } catch (NoSuchMethodException e2) { /* fall through */ }
            }
            if (gm != null) {
                Object mc = gm.invoke(event);
                if (mc instanceof MessageChain) {
                    StringBuilder sb = new StringBuilder();
                    ((MessageChain) mc).forEach(e -> {
                        if (e instanceof PlainText) sb.append(e.toString());
                        else sb.append(e.toString());
                    });
                    return sb.toString().trim();
                }
                return mc != null ? mc.toString().trim() : "";
            }
        } catch (Exception ignored) {}
        return "";
    }

    private String getSenderId(Object event) {
        try {
            // 尝试 getSender() → getId()
            Method gs = event.getClass().getMethod("getSender");
            Object sender = gs.invoke(event);
            if (sender != null) {
                try { Method gid = sender.getClass().getMethod("getId");
                      return String.valueOf(gid.invoke(sender)); } catch (Exception e) {}
                return sender.toString();
            }
        } catch (Exception e) {}
        return "unknown";
    }

    // ==================== Misc ====================

    public UserIdCompatLayer getUserIdCompat() { return userIdCompat; }

    private void printBanner() {
        getLogger().warn("\n" +
                " __   __ _                __  __  _               \n" +
                " \\ \\ / /(_)              |  \\/  |(_)              \n" +
                "  \\ V /  _   __ _   ___  | \\  / | _  _ __    __ _ \n" +
                "   > <  | | / _` | / _ \\ | |\\/| || || '_ \\  / _` |\n" +
                "  / . \\ | || (_| || (_) || |  | || || | | || (_| |\n" +
                " /_/ \\_\\|_| \\__,_| \\___/ |_|  |_||_||_| |_| \\__, |\n" +
                "                                             __/ |\n" +
                "                                            |___/ \n" +
                "                                        @" + SPONSOR + "\n" +
                "version: " + XiaoMingBot.VERSION + " (QQ Guild)\n" +
                "github: " + GITHUB + "\n");
    }
}
