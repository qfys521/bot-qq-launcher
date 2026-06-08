package cn.qfys521.qq.compat;

import cn.chuanwise.toolkit.preservable.AbstractPreservable;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 用户 ID 兼容层。
 * <p>
 * 核心问题：QQ 频道用户 ID 是字符串（如 "user_abc123"），
 * 而小明框架（基于 Mirai）用户 ID 统一用 {@code long} 类型。
 * </p>
 * <p>
 * 本兼容层提供双向映射：
 * <ul>
 *   <li>QQ 字符串 ID → 内部 long ID（首次遇到时自动分配）</li>
 *   <li>内部 long ID → QQ 字符串 ID（反向查询）</li>
 * </ul>
 * </p>
 *
 * <h3>工作原理</h3>
 * <ol>
 *   <li>当一个 QQ 频道用户首次发消息时，为其分配一个唯一的 long ID</li>
 *   <li>后续所有框架内部操作使用该 long ID</li>
 *   <li>当需要调用 QQ API 时，通过 long ID 找回原始字符串 ID</li>
 * </ol>
 *
 * @author qfys521
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserIdCompatLayer extends AbstractPreservable {

    private static final Logger LOGGER = LoggerFactory.getLogger("UserIdCompat");

    /** 字符串 ID → 内部 long ID */
    private final Map<String, Long> stringToLong = new ConcurrentHashMap<>();

    /** 内部 long ID → 字符串 ID */
    private final Map<Long, String> longToString = new ConcurrentHashMap<>();

    /** ID 分配器，从 100000 开始避开 QQ 真实号码 */
    private final AtomicLong idAllocator = new AtomicLong(100000);

    /**
     * 获取或创建用户的内部 long ID。
     * 首次遇到该 QQ 用户时自动分配一个唯一 ID。
     *
     * @param qqUserId QQ 频道用户字符串 ID
     * @return 内部 long ID
     */
    public long getOrCreateLongId(String qqUserId) {
        if (qqUserId == null || qqUserId.isEmpty()) {
            return 0L;
        }

        return stringToLong.computeIfAbsent(qqUserId, k -> {
            long newId = idAllocator.incrementAndGet();
            longToString.put(newId, qqUserId);
            LOGGER.debug("新用户映射: {} → {}", qqUserId, newId);
            return newId;
        });
    }

    /**
     * 通过内部 long ID 获取原始 QQ 字符串 ID。
     *
     * @param longId 内部 long ID
     * @return QQ 字符串 ID，找不到返回 null
     */
    public String getQqStringId(long longId) {
        return longToString.get(longId);
    }

    /**
     * 检查给定 ID 是否已注册。
     */
    public boolean isRegistered(String qqUserId) {
        return stringToLong.containsKey(qqUserId);
    }

    /**
     * 检查给定 long ID 是否已注册。
     */
    public boolean isRegistered(long longId) {
        return longToString.containsKey(longId);
    }

    /**
     * 获取已注册用户数量。
     */
    public int getUserCount() {
        return stringToLong.size();
    }

    /**
     * 清空所有映射（谨慎使用）。
     */
    public void clear() {
        stringToLong.clear();
        longToString.clear();
        idAllocator.set(100000);
    }
}
