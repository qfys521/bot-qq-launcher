package cn.qfys521.qq;

import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.contact.contact.XiaoMingContact;
import cn.chuanwise.xiaoming.contact.message.Message;
import cn.chuanwise.xiaoming.interactor.context.InteractorContext;
import cn.chuanwise.xiaoming.property.PropertyType;
import cn.chuanwise.xiaoming.recept.ReceptionTask;
import cn.chuanwise.xiaoming.recept.Receptionist;
import cn.chuanwise.xiaoming.user.XiaoMingUser;
import io.github.kloping.qqbot.api.message.MessageReceiveEvent;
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
    private final MessageReceiveEvent lastEvent;
    private final boolean isDirect;
    private final Map<PropertyType<?>, Object> properties = new HashMap<>();
    private final Logger logger;
    private final Set<String> tags = new HashSet<>(Set.of("all"));
    private Receptionist receptionist;
    private ReceptionTask<XiaoMingUser<XiaoMingContact<?>>> receptionTask;
    private InteractorContext interactorContext;

    public QqUser(QqXiaoMingBotImpl bot, long internalId, String qqUserId,
                  MessageReceiveEvent lastEvent, boolean isDirect) {
        this.bot = bot;
        this.internalId = internalId;
        this.qqUserId = qqUserId;
        this.lastEvent = lastEvent;
        this.isDirect = isDirect;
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
            lastEvent.send(formatted);
        } catch (Exception ignored) {
            try { lastEvent.getRawMessage().send(formatted); } catch (Exception ignored2) {}
        }
        return Optional.of(new QqMessage(bot, formatted, lastEvent));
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
