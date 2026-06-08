package cn.qfys521.qq.adapter;

import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.xiaoming.contact.contact.XiaoMingContact;
import cn.chuanwise.xiaoming.contact.message.Message;
import net.mamoe.mirai.contact.Contact;
import net.mamoe.mirai.message.data.Image;
import net.mamoe.mirai.message.data.MessageChain;
import net.mamoe.mirai.utils.ExternalResource;

import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * QQ 频道联系人适配器。
 * 提供一个非 null 的 Contact 对象，满足 Interactor 对 contact.getClass() 的要求。
 */
public class QqContact implements XiaoMingContact<Contact> {

    private final XiaoMingBot bot;
    private final long code;
    private final String name;

    public QqContact(XiaoMingBot bot, long code, String name) {
        this.bot = bot;
        this.code = code;
        this.name = name;
    }

    @Override public XiaoMingBot getXiaoMingBot() { return bot; }
    @Override public void setXiaoMingBot(XiaoMingBot b) {}

    @Override public long getCode() { return code; }
    @Override public String getName() { return name; }
    @Override public String getAlias() { return name; }
    @Override public String getAliasAndCode() { return name + "(" + code + ")"; }
    @Override public String getAvatarUrl() { return ""; }

    @Override public Contact getMiraiContact() { return null; }

    @Override public Optional<Message> sendMessage(String msg, Object... args) {
        String formatted = bot.getLanguageManager().formatAdditional(msg, x -> null, args);
        System.out.println("[QQ→" + name + "] " + formatted);
        return Optional.empty();
    }

    @Override public Optional<Message> sendMessage(MessageChain mc) {
        return sendMessage(mc != null ? mc.contentToString() : "");
    }

    @Override public Optional<Message> nextMessage(long timeout, Predicate<Message> filter) {
        return Optional.empty();
    }

    @Override public Image uploadImage(ExternalResource resource) { return null; }

    @Override public Set<String> getTags() { return Set.of("qq-channel", String.valueOf(code)); }
    @Override public Set<String> getOriginalTags() { return Set.of(String.valueOf(code)); }
    @Override public void flush() {}
    @Override public boolean addTag(String tag) { return false; }
    @Override public boolean hasTag(String tag) { return "qq-channel".equals(tag); }
    @Override public boolean removeTag(String tag) { return false; }
}
