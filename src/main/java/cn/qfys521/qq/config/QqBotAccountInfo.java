package cn.qfys521.qq.config;

import cn.chuanwise.toolkit.preservable.AbstractPreservable;
import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * QQ 频道机器人账号配置。
 * 配置文件: bot-config.json
 *
 * @author qfys521
 */
@Getter
@Setter
public class QqBotAccountInfo extends AbstractPreservable {
    /** QQ 开放平台 AppID */
    private String appid;

    /** QQ 开放平台 Token */
    private String token;

    /** QQ 开放平台 Secret（V2 群聊需要） */
    private String secret;

    /** 连接方式: "ws" (WebSocket, 默认) 或 "webhook" */
    private String connectMode = "ws";

    /** Webhook 模式端口，默认 8080 */
    private int webhookPort = 8080;

    /** Webhook 模式路径，默认 "/webhook0" */
    private String webhookPath = "/webhook0";

    /** 已注册的管理员 ID 集合 */
    private Set<Long> adminIds = new LinkedHashSet<>();

    /** 是否使用沙箱环境 */
    private boolean sandbox;
}
