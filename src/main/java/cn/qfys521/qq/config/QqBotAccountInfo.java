package cn.qfys521.qq.config;

import cn.chuanwise.toolkit.preservable.AbstractPreservable;
import lombok.Getter;
import lombok.Setter;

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

    /** 管理员 QQ 号（用于小明权限系统） */
    private long adminId;

    /** 是否使用沙箱环境 */
    private boolean sandbox;
}
