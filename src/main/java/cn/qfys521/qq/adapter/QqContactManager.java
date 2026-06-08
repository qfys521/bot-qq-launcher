package cn.qfys521.qq.adapter;

import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.contact.ContactManager;
import cn.chuanwise.xiaoming.contact.contact.*;
import cn.chuanwise.xiaoming.contact.message.Message;
import cn.chuanwise.xiaoming.event.MessageEvent;
import cn.chuanwise.xiaoming.event.SendMessageEvent;
import cn.chuanwise.xiaoming.object.ModuleObjectImpl;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.Future;

/**
 * QQ 频道联系人管理器。
 * 不依赖 Mirai Bot API，所有 QQ 联系人操作返回空。
 */
public class QqContactManager extends ModuleObjectImpl implements ContactManager {

    private final List<MessageEvent> recentMessageEvents = Collections.synchronizedList(new ArrayList<>());
    private final List<SendMessageEvent> recentSentMessageEvents = new ArrayList<>();
    private final Object condition = new Object();

    public QqContactManager(XiaoMingBot bot) {
        super(bot);
    }

    @Override public List<MessageEvent> getRecentMessageEvents() { return recentMessageEvents; }
    @Override public List<SendMessageEvent> getRecentSentMessageEvents() { return recentSentMessageEvents; }

    @Override public PrivateContact getBotPrivateContact() { return null; }
    @Override public Optional<PrivateContact> getPrivateContact(long code) { return Optional.empty(); }
    @Override public Optional<GroupContact> getGroupContact(long code) { return Optional.empty(); }
    @Override public Optional<MemberContact> getMemberContact(long groupCode, long accountCode) { return Optional.empty(); }

    @Override
    public void onNextMessageEvent(MessageEvent messageEvent) {
        recentMessageEvents.add(messageEvent);
        synchronized (condition) { condition.notifyAll(); }
    }

    @Override
    public Optional<MessageEvent> nextMessageEvent(long timeout, java.util.function.Predicate<MessageEvent> filter) throws InterruptedException {
        return Optional.empty();
    }

    @Override public List<SendMessageEvent> getSendMessageList() { return Collections.emptyList(); }

    @Override
    public Future<Optional<Message>> readyToSend(SendMessageEvent event) {
        return getXiaoMingBot().getScheduler().run(() -> Optional.empty());
    }

    @Override public List<MemberContact> getMemberContactPossibly(long code) { return Collections.emptyList(); }
    @Override public List<XiaoMingContact> getPrivateContactPossibly(long code) { return Collections.emptyList(); }
    @Override public List<GroupContact> getGroupContacts() { return Collections.emptyList(); }
    @Override public List<PrivateContact> getPrivateContacts() { return Collections.emptyList(); }

    @Override public Logger getLogger() { return getXiaoMingBot().getLogger(); }
}
