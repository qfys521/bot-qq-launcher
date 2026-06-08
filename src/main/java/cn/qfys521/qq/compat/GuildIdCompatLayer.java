package cn.qfys521.qq.compat;

import cn.chuanwise.toolkit.preservable.AbstractPreservable;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 频道/群组 ID 兼容层。
 * QQ 频道群组 ID 是字符串，小明框架用 long。
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class GuildIdCompatLayer extends AbstractPreservable {

    private static final Logger LOGGER = LoggerFactory.getLogger("GuildIdCompat");

    private final Map<String, Long> stringToLong = new ConcurrentHashMap<>();
    private final Map<Long, String> longToString = new ConcurrentHashMap<>();
    private final AtomicLong idAllocator = new AtomicLong(800000);

    public long getOrCreateLongId(String qqGuildId) {
        if (qqGuildId == null || qqGuildId.isEmpty()) return 0L;
        return stringToLong.computeIfAbsent(qqGuildId, k -> {
            long newId = idAllocator.incrementAndGet();
            longToString.put(newId, qqGuildId);
            LOGGER.debug("新频道映射: {} → {}", qqGuildId, newId);
            return newId;
        });
    }

    public String getQqStringId(long longId) {
        return longToString.get(longId);
    }

    public int getCount() { return stringToLong.size(); }
}
