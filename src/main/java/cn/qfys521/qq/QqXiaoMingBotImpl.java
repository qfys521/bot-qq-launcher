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
    private cn.qfys521.qq.compat.GuildIdCompatLayer guildIdCompat;
    private Runnable initCallback;

    public QqXiaoMingBotImpl(Bot fakeBot, String appid, String token, String secret,
                              String connectMode, int webhookPort, String webhookPath,
                              boolean sandbox, UserIdCompatLayer userIdCompat,
                              cn.qfys521.qq.compat.GuildIdCompatLayer guildIdCompat) {
        super(fakeBot);
        this.appid = appid;
        this.token = token;
        this.secret = secret;
        this.connectMode = connectMode;
        this.webhookPort = webhookPort;
        this.webhookPath = webhookPath;
        this.sandbox = sandbox;
        this.userIdCompat = userIdCompat;
        this.guildIdCompat = guildIdCompat;
    }

    @Override
    public void start() {
        setStatus(Status.ENABLING);
        printBanner();
        getLogger().info("正在启动 QQ 频道小明 (appid={}, mode={})...", appid, connectMode);

        // 1. 创建 QQ 频道连接（initQqMode 需要 starter）
        starter = createStarter();

        // 2. 初始化小明框架
        initQqMode();

        // 3. 启动 QQ 连接
        starter.run();

        // 4. 注册事件桥接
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
        setContactManager(new cn.qfys521.qq.adapter.QqContactManager(this, starter, guildIdCompat));
        setAccountManager(new cn.qfys521.qq.adapter.QqAccountManager(this));

        // 注册 QQ 回复桥接（小明 SendMessageEvent → QQ API）
        registerOutgoingBridge();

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

    // ==================== QQ → 小明 事件桥接 ====================

    /**
     * qqpd-bot-java 事件 → 小明 MessageEvent 桥接器。
     * 支持所有 QQ 消息类型：频道、私信、V2 单聊、V2 群聊。
     */
    private class QqEventBridge extends ListenerHost {

        // -- V1 事件 --
        @ListenerHost.EventReceiver
        public void onChannel(io.github.kloping.qqbot.api.message.MessageChannelReceiveEvent e) {
            dispatch(e);
        }

        @ListenerHost.EventReceiver
        public void onDirect(io.github.kloping.qqbot.api.message.MessageDirectReceiveEvent e) {
            dispatch(e);
        }

        // -- V2 事件 --
        @ListenerHost.EventReceiver
        public void onFriend(io.github.kloping.qqbot.api.v2.FriendMessageEvent e) {
            dispatch(e);
        }

        @ListenerHost.EventReceiver
        public void onGroup(io.github.kloping.qqbot.api.v2.GroupMessageEvent e) {
            dispatch(e);
        }

        // -- catch-all --
        @ListenerHost.EventReceiver
        public void onAny(MessageEvent e) {
            // 避免重复：如果已被上面的具体处理器处理过，跳过
            if (e instanceof io.github.kloping.qqbot.api.message.MessageChannelReceiveEvent
             || e instanceof io.github.kloping.qqbot.api.message.MessageDirectReceiveEvent
             || e instanceof io.github.kloping.qqbot.api.v2.FriendMessageEvent
             || e instanceof io.github.kloping.qqbot.api.v2.GroupMessageEvent) {
                return;
            }
            dispatch(e);
        }

        private void dispatch(Object qqEvent) {
            try {
                String content = extractText(qqEvent);
                if (content.isEmpty()) return;

                String qqUserId = getSenderId(qqEvent);
                long internalId = userIdCompat.getOrCreateLongId(qqUserId);

                QqUser user = new QqUser(QqXiaoMingBotImpl.this, internalId, qqUserId, qqEvent);
                QqMessage msg = new QqMessage(QqXiaoMingBotImpl.this, content, qqEvent);

                cn.chuanwise.xiaoming.event.MessageEvent xmEvent =
                        new cn.chuanwise.xiaoming.event.MessageEvent(user, msg);
                xmEvent.setXiaoMingBot(QqXiaoMingBotImpl.this);

                getContactManager().onNextMessageEvent(xmEvent);
                getStatistician().increaseCallNumber();
                getScheduler().run(new QqReceptionTask(user, msg));

            } catch (Exception ex) {
                getLogger().error("处理 QQ 消息时出错", ex);
            }
        }

        @Override public boolean handleException(Throwable e) {
            getLogger().error("QQ 事件异常", e);
            return false;
        }
    }

    // ==================== 小明 → QQ 回复桥接 ====================

    /**
     * 注册小明内部 SendMessageEvent 监听器，将回复转发到 QQ。
     */
    private void registerOutgoingBridge() {
        getEventManager().registerListener(
                cn.chuanwise.xiaoming.event.SendMessageEvent.class,
                cn.chuanwise.xiaoming.listener.ListenerPriority.NORMAL,
                false,
                event -> {
                    try {
                        if (event.isCancelled()) return;
                        cn.chuanwise.xiaoming.contact.contact.XiaoMingContact target = event.getTarget();
                        if (target != null) {
                            // 标准路径：通过 contact 发送
                            target.sendMessage(event.getMessageChain());
                        }
                    } catch (Exception ignored) {}
                },
                null  // kernel listener
        );
        getLogger().info("QQ 回复桥接监听器已就绪");
    }

    // ==================== 公共工具方法 ====================

    static String extractText(Object event) {
        // 1. getMessage() → MessageChain → PlainText
        try {
            Method gm = event.getClass().getMethod("getMessage");
            Object mc = gm.invoke(event);
            if (mc instanceof MessageChain) {
                StringBuilder sb = new StringBuilder();
                for (Object e : (MessageChain) mc) {
                    sb.append(e.toString());
                }
                return sb.toString().trim();
            }
            if (mc != null) return mc.toString().trim();
        } catch (Exception ignored) {}

        // 2. getContent() → raw string
        try {
            Method gc = event.getClass().getMethod("getContent");
            Object c = gc.invoke(event);
            if (c != null) return c.toString().trim();
        } catch (Exception ignored) {}

        // 3. getRawMessage().toString()
        try {
            Method grm = event.getClass().getMethod("getRawMessage");
            Object rm = grm.invoke(event);
            if (rm != null) return rm.toString().trim();
        } catch (Exception ignored) {}

        return "";
    }

    static String getSenderId(Object event) {
        try {
            Method gs = event.getClass().getMethod("getSender");
            Object sender = gs.invoke(event);
            if (sender != null) {
                try {
                    Method gid = sender.getClass().getMethod("getId");
                    return String.valueOf(gid.invoke(sender));
                } catch (Exception e) {
                    return sender.toString();
                }
            }
        } catch (Exception ignored) {}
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
