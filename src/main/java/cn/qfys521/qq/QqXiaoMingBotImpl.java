package cn.qfys521.qq;

import cn.chuanwise.toolkit.preservable.Preservable;
import cn.chuanwise.toolkit.preservable.loader.FileLoader;
import cn.chuanwise.toolkit.serialize.Serializer;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.bot.XiaoMingBotImpl;
import cn.chuanwise.xiaoming.event.XiaoMingStopEvent;
import cn.chuanwise.xiaoming.exception.XiaoMingRuntimeException;
import cn.chuanwise.xiaoming.object.XiaoMingObject;
import net.mamoe.mirai.Bot;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * QQ 频道小明 Bot 实现。
 * 继承 XiaoMingBotImpl，覆盖 start/stop 跳过 Mirai 特有逻辑。
 */
public class QqXiaoMingBotImpl extends XiaoMingBotImpl {

    public QqXiaoMingBotImpl(Bot fakeBot) {
        super(fakeBot);
    }

    @Override
    public void start() {
        setStatus(Status.ENABLING);
        printBanner();
        getLogger().info("正在启动 QQ 频道小明……");
        initQqMode();
        setStatus(Status.ENABLED);
        getLogger().info("QQ 频道小明启动完成！");
    }

    @Override
    public synchronized void stop() {
        if (isDisabled()) {
            throw new XiaoMingRuntimeException("can not stop a stopped bot");
        }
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

    /**
     * QQ 模式初始化。在 start() 中调用，此时 status 为 ENABLING。
     * 外部可通过此钩子注册内核监听器。
     */
    protected void initQqMode() {
        makeDirectories();
        load();
        registerCoreModules();
        try {
            getPluginManager().initialize();
        } catch (Throwable t) {
            getLogger().error("加载插件时出现异常", t);
        }
        // 触发初始化回调
        if (initCallback != null) {
            initCallback.run();
        }
    }

    private Runnable initCallback;

    /** 注册一个在 bot 初始化完成前（status=ENABLING 时）执行的回调 */
    public void onInit(Runnable callback) {
        this.initCallback = callback;
    }

    // ---- 以下为 XiaoMingBotImpl 的 package-private 方法的复制 ----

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
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new cn.chuanwise.xiaoming.exception.XiaoMingInitializeException(
                        "无法创建目录：" + dir.getAbsolutePath());
            }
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
                "version: " + XiaoMingBot.VERSION + " (QQ Guild Mode)\n" +
                "github: " + GITHUB + "\n");
    }
}
