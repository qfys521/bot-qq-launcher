package cn.qfys521.qq.adapter;

import cn.chuanwise.toolkit.box.Box;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.contact.ContactManager;
import cn.chuanwise.xiaoming.contact.contact.*;
import cn.chuanwise.xiaoming.contact.message.Message;
import cn.chuanwise.xiaoming.event.MessageEvent;
import cn.chuanwise.xiaoming.event.SendMessageEvent;
import cn.chuanwise.xiaoming.object.ModuleObjectImpl;
import cn.qfys521.qq.compat.GuildIdCompatLayer;
import io.github.kloping.qqbot.Starter;
import io.github.kloping.qqbot.entities.Bot;
import net.mamoe.mirai.message.data.MessageChain;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.Future;

/**
 * QQ 频道联系人管理器。
 * 不依赖 Mirai，直接通过 qqpd API 发送消息。
 */
public class QqContactManager extends ModuleObjectImpl implements ContactManager {

    private final List<MessageEvent> recentMessageEvents = Collections.synchronizedList(new ArrayList<>());
    private final List<SendMessageEvent> recentSentMessageEvents = new ArrayList<>();
    private final Object condition = new Object();
    private final Starter starter;
    private final GuildIdCompatLayer guildIdCompat;

    public QqContactManager(XiaoMingBot xmBot, Starter starter, GuildIdCompatLayer guildIdCompat) {
        super(xmBot);
        this.starter = starter;
        this.guildIdCompat = guildIdCompat;
    }

    /** 延迟获取 Bot（starter.run() 之后才可用） */
    private Bot getQqpdBot() {
        return starter != null ? starter.getBot() : null;
    }

    // ==================== 消息发送 ====================

    @Override
    public Future<Optional<Message>> readyToSend(SendMessageEvent event) {
        return getXiaoMingBot().getScheduler().run(() -> {
            try {
                if (event.isCancelled()) return Optional.empty();

                XiaoMingContact contact = event.getTarget();
                MessageChain chain = event.getMessageChain();
                String text = chain != null ? chain.contentToString() : "";
                if (text.isEmpty()) return Optional.empty();

                boolean sent = false;

                // 群消息
                if (contact instanceof GroupContact) {
                    String guildId = guildIdCompat.getQqStringId(contact.getCode());
                    if (guildId != null && getQqpdBot() != null) {
                        io.github.kloping.qqbot.entities.qqpd.Guild guild = getQqpdBot().getGuild(guildId);
                        if (guild != null) {
                            java.util.List<io.github.kloping.qqbot.entities.qqpd.Channel> channels = guild.channels();
                            if (channels != null && !channels.isEmpty()) {
                                channels.get(0).send(text);
                                sent = true;
                            }
                        }
                    }
                }

                // 私聊 — 通过 QqUser.sendMessage() 处理（绑定了原始事件），此处跳过

                if (sent) {
                    recentSentMessageEvents.add(event);
                    return Optional.empty(); // 无 Message 对象返回
                }
            } catch (Exception e) {
                getLogger().error("发送 QQ 消息失败", e);
            }
            return Optional.empty();
        });
    }

    @Override
    public Optional<Message> sendGroupMessage(long group, MessageChain messages) {
        return sendGroupMessage(group, messages != null ? messages.contentToString() : "");
    }

    @Override
    public Optional<Message> sendGroupMessage(long group, String message, Object... args) {
        String text = getXiaoMingBot().getLanguageManager().formatAdditional(message, x -> null, args);
        String guildId = guildIdCompat.getQqStringId(group);
        if (guildId != null && getQqpdBot() != null) {
            try {
                io.github.kloping.qqbot.entities.qqpd.Guild guild = getQqpdBot().getGuild(guildId);
                if (guild != null) {
                    java.util.List<io.github.kloping.qqbot.entities.qqpd.Channel> channels = guild.channels();
                    if (channels != null && !channels.isEmpty()) {
                        channels.get(0).send(text);
                    }
                }
            } catch (Exception e) {
                getLogger().error("发送群消息失败", e);
            }
        }
        return Optional.empty();
    }

    // ==================== 联系人查询（QQ 频道无 Mirai Contact） ====================

    @Override public PrivateContact getBotPrivateContact() { return null; }
    @Override public Optional<PrivateContact> getPrivateContact(long code) { return Optional.empty(); }
    @Override public Optional<GroupContact> getGroupContact(long code) { return Optional.empty(); }
    @Override public Optional<MemberContact> getMemberContact(long gc, long ac) { return Optional.empty(); }
    @Override public List<MemberContact> getMemberContactPossibly(long code) { return Collections.emptyList(); }
    @Override public List<XiaoMingContact> getPrivateContactPossibly(long code) { return Collections.emptyList(); }
    @Override public List<GroupContact> getGroupContacts() { return Collections.emptyList(); }
    @Override public List<PrivateContact> getPrivateContacts() { return Collections.emptyList(); }

    // ==================== 事件缓存 ====================

    @Override public List<MessageEvent> getRecentMessageEvents() { return recentMessageEvents; }
    @Override public List<SendMessageEvent> getRecentSentMessageEvents() { return recentSentMessageEvents; }
    @Override public List<SendMessageEvent> getSendMessageList() { return Collections.emptyList(); }

    @Override
    public void onNextMessageEvent(MessageEvent e) {
        recentMessageEvents.add(e);
        synchronized (condition) { condition.notifyAll(); }
    }

    @Override
    public Optional<MessageEvent> nextMessageEvent(long timeout, java.util.function.Predicate<MessageEvent> filter)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout;
        int startSize = recentMessageEvents.size();
        synchronized (condition) {
            while (System.currentTimeMillis() < deadline) {
                // 检查从调用以来是否有新事件
                for (int i = startSize; i < recentMessageEvents.size(); i++) {
                    MessageEvent e = recentMessageEvents.get(i);
                    if (filter.test(e)) return Optional.of(e);
                }
                long remain = deadline - System.currentTimeMillis();
                if (remain <= 0) break;
                condition.wait(Math.min(remain, 500));
            }
        }
        // 最后一次检查
        for (int i = startSize; i < recentMessageEvents.size(); i++) {
            MessageEvent e = recentMessageEvents.get(i);
            if (filter.test(e)) return Optional.of(e);
        }
        return Optional.empty();
    }

    @Override public Logger getLogger() { return getXiaoMingBot().getLogger(); }
}
