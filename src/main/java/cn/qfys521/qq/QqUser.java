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

public class QqUser implements XiaoMingUser<XiaoMingContact<?>> {

    private final QqXiaoMingBotImpl bot;
    private final long internalId;
    private final String qqUserId;
    private final Object rawEvent;
    private final cn.qfys521.qq.adapter.QqContact contact;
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
        this.contact = new cn.qfys521.qq.adapter.QqContact(bot, internalId, qqUserId);
    }

    @Override public XiaoMingBot getXiaoMingBot() { return bot; }
    @Override public void setXiaoMingBot(XiaoMingBot b) {}
    @Override public Logger getLogger() { return logger; }
    @Override public long getCode() { return internalId; }
    @Override public String getCompleteName() { return "QQ用户(" + qqUserId + ")"; }
    @Override public XiaoMingContact<?> getContact() { return contact; }

    @Override public Receptionist getReceptionist() { return receptionist; }
    @Override public void setReceptionist(Receptionist r) { this.receptionist = r; }
    @Override public ReceptionTask<XiaoMingUser<XiaoMingContact<?>>> getReceptionTask() { return receptionTask; }
    @Override public void setReceptionTask(ReceptionTask<XiaoMingUser<XiaoMingContact<?>>> t) { this.receptionTask = t; }
    @Override public InteractorContext getInteractorContext() { return interactorContext; }
    @Override public void setInteractorContext(InteractorContext c) { this.interactorContext = c; }

    @Override public Optional<Message> sendMessage(String msg, Object... args) {
        String formatted = bot.getLanguageManager().formatAdditional(msg, x -> null, args);
        try {
            // V2 事件: event.send() 直接可用
            try {
                java.lang.reflect.Method sm = rawEvent.getClass().getMethod("send", String.class);
                sm.invoke(rawEvent, formatted);
                return Optional.of(new QqMessage(bot, formatted, rawEvent));
            } catch (NoSuchMethodException ignored) {}

            // V1 事件: getRawMessage().send()
            try {
                java.lang.reflect.Method grm = rawEvent.getClass().getMethod("getRawMessage");
                Object rm = grm.invoke(rawEvent);
                if (rm != null) {
                    java.lang.reflect.Method sm2 = rm.getClass().getMethod("send", String.class);
                    sm2.invoke(rm, formatted);
                    return Optional.of(new QqMessage(bot, formatted, rawEvent));
                }
            } catch (Exception ignored) {}

            // 最后尝试: 通过 Channel.send()
            try {
                java.lang.reflect.Method gm = rawEvent.getClass().getMethod("getMessage");
                Object msgObj = gm.invoke(rawEvent);
                if (msgObj != null) {
                    java.lang.reflect.Method gch = msgObj.getClass().getMethod("getChannel");
                    Object channel = gch.invoke(msgObj);
                    if (channel != null) {
                        java.lang.reflect.Method chs = channel.getClass().getMethod("send", String.class);
                        chs.invoke(channel, formatted);
                        return Optional.of(new QqMessage(bot, formatted, rawEvent));
                    }
                }
            } catch (Exception ignored) {}

            bot.getLogger().warn("所有 QQ 回复方法均失败: {}", formatted);
        } catch (Exception e) {
            bot.getLogger().error("QQ 回复异常: {}", e.getMessage());
        }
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
