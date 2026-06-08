package cn.qfys521.qq;

import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.contact.contact.XiaoMingContact;
import cn.chuanwise.xiaoming.contact.message.Message;
import cn.chuanwise.xiaoming.interactor.context.InteractorContext;
import cn.chuanwise.xiaoming.property.PropertyType;
import cn.chuanwise.xiaoming.recept.ReceptionTask;
import cn.chuanwise.xiaoming.recept.Receptionist;
import cn.chuanwise.xiaoming.user.XiaoMingUser;
import net.mamoe.mirai.message.data.MessageChain;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * QQ 频道用户实现。
 * 不实现 ConsoleXiaoMingUser，确保消息能正常路由到交互器系统。
 */
public class QqUser implements XiaoMingUser<XiaoMingContact<?>> {

    private final QqXiaoMingBotImpl bot;
    private final long internalId;
    private final String qqUserId;
    private final Object rawEvent;
    private final Map<PropertyType<?>, Object> properties = new HashMap<>();
    private final Logger logger;
    private final Set<String> tags = new HashSet<>(Set.of("all"));
    private Receptionist receptionist;
    private ReceptionTask<XiaoMingUser<XiaoMingContact<?>>> receptionTask;
    private InteractorContext interactorContext;

    public QqUser(QqXiaoMingBotImpl bot, long internalId, String qqUserId, Object rawEvent) {
        this.bot = bot;
        this.internalId = internalId;
        this.qqUserId = qqUserId;
        this.rawEvent = rawEvent;
        this.logger = LoggerFactory.getLogger("QqUser-" + internalId);
    }

    @Override public XiaoMingBot getXiaoMingBot() { return bot; }
    @Override public void setXiaoMingBot(XiaoMingBot b) {}
    @Override public Logger getLogger() { return logger; }
    @Override public long getCode() { return internalId; }
    @Override public String getCompleteName() { return "QQ用户(" + qqUserId + ")"; }
    @Override public XiaoMingContact<?> getContact() { return null; }

    @Override public Receptionist getReceptionist() { return receptionist; }
    @Override public void setReceptionist(Receptionist r) { this.receptionist = r; }
    @Override public ReceptionTask<XiaoMingUser<XiaoMingContact<?>>> getReceptionTask() { return receptionTask; }
    @Override public void setReceptionTask(ReceptionTask<XiaoMingUser<XiaoMingContact<?>>> t) { this.receptionTask = t; }
    @Override public InteractorContext getInteractorContext() { return interactorContext; }
    @Override public void setInteractorContext(InteractorContext c) { this.interactorContext = c; }

    @Override public Optional<Message> sendMessage(String msg, Object... args) {
        String formatted = bot.getLanguageManager().formatAdditional(msg, x -> null, args);
        try {
            // 通过反射调用 event.send() 或 getRawMessage().send()
            try {
                java.lang.reflect.Method sm = rawEvent.getClass().getMethod("send", String.class);
                sm.invoke(rawEvent, formatted);
            } catch (NoSuchMethodException e1) {
                java.lang.reflect.Method grm = rawEvent.getClass().getMethod("getRawMessage");
                Object rm = grm.invoke(rawEvent);
                if (rm != null) {
                    java.lang.reflect.Method sm2 = rm.getClass().getMethod("send", String.class);
                    sm2.invoke(rm, formatted);
                }
            }
        } catch (Exception ignored) {}
        return Optional.of(new QqMessage(bot, formatted, rawEvent));
    }

    @Override public Optional<Message> sendMessage(MessageChain mc) {
        return sendMessage(mc != null ? mc.contentToString() : "");
    }

    @Override public Optional<Message> sendPrivateMessage(String msg, Object... args) {
        return sendMessage(msg, args);
    }

    @Override public Optional<Message> sendError(String miraiCode, Object... contexts) {
        return sendMessage("ヾ(≧へ≦)〃 " + miraiCode, contexts);
    }

    @Override public void nudge() {}
    @Override public boolean onNextMessage(MessageChain messages) {
        return onNextMessage(messages != null ? messages.contentToString() : "");
    }

    /**
     * 覆盖默认 getAccount()，跳过 Mirai ContactList 查找。
     * QQ 频道没有 Mirai Contact，直接操作内部 Map 避免触发 Mirai API。
     */
    @Override
    public cn.chuanwise.xiaoming.account.Account getAccount() {
        cn.chuanwise.xiaoming.account.AccountManager am = bot.getAccountManager();
        return am.getAccount(getCode()).orElseGet(() -> {
            // 直接向内部 Map 插入 Account，绕过 createAccount() 中的 Mirai Contact 查找
            java.util.Map<Long, cn.chuanwise.xiaoming.account.Account> map = am.getAccounts();
            cn.chuanwise.xiaoming.account.Account a =
                    new cn.chuanwise.xiaoming.account.Account() {
                        private long code = getCode();
                        private String alias;
                        private boolean admin;
                        private boolean banned;
                        private final Set<String> tags = new java.util.concurrent.CopyOnWriteArraySet<>();
                        @Override public long getCode() { return code; }
                        @Override public void setCode(long c) { code = c; }
                        @Override public boolean isAdministrator() { return admin; }
                        @Override public void setAdministrator(boolean a) { admin = a; }
                        @Override public boolean isBanned() { return banned; }
                        @Override public void setBanned(boolean b) { banned = b; }
                        @Override public String getAlias() { return alias; }
                        @Override public void setAlias(String a) { alias = a; }
                        @Override public Set<String> getTags() { return tags; }
                        @Override public void flush() {}
                        @Override public boolean addTag(String t) { return tags.add(t); }
                        @Override public boolean hasTag(String t) { return tags.contains(t); }
                        @Override public boolean removeTag(String t) { return tags.remove(t); }
                    };
            a.flush();
            map.put(getCode(), a);
            return a;
        });
    }

    // Tags
    @Override public Set<String> getTags() { return Collections.unmodifiableSet(tags); }
    @Override public Set<String> getOriginalTags() { return Set.of("all"); }
    @Override public void flush() {}
    @Override public boolean addTag(String tag) { return tags.add(tag); }
    @Override public boolean hasTag(String tag) { return tags.contains(tag); }
    @Override public boolean removeTag(String tag) { return tags.remove(tag); }

    // PropertyHandler
    @Override public Map<PropertyType, Object> getProperties() { return (Map) properties; }
    @Override public <T> cn.chuanwise.toolkit.container.Container<T> getProperty(PropertyType<T> type) {
        return cn.chuanwise.toolkit.container.Container.of((T) properties.get(type));
    }
    @Override public <T> void setProperty(PropertyType<T> type, T value) { properties.put(type, value); }
    @Override public <T> cn.chuanwise.toolkit.container.Container<T> removeProperty(PropertyType<T> type) {
        return cn.chuanwise.toolkit.container.Container.of((T) properties.remove(type));
    }
    @Override public <T> cn.chuanwise.toolkit.container.Container<T> waitProperty(PropertyType<T> type, long timeout) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout;
        while (System.currentTimeMillis() < deadline) {
            cn.chuanwise.toolkit.container.Container<T> v = getProperty(type);
            if (v.isPresent()) return v;
            Thread.sleep(100);
        }
        return cn.chuanwise.toolkit.container.Container.empty();
    }
}
