package cn.qfys521.qq.adapter;

import cn.chuanwise.xiaoming.account.Account;
import cn.chuanwise.xiaoming.account.AccountImpl;
import cn.chuanwise.xiaoming.account.AccountManagerImpl;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;
import cn.chuanwise.util.Maps;

/**
 * QQ 频道账号管理器。
 * 覆盖 createAccount()，跳过 Mirai Contact 查找获取用户昵称。
 */
public class QqAccountManager extends AccountManagerImpl {

    public QqAccountManager(XiaoMingBot bot) {
        super();
        setXiaoMingBot(bot);
    }

    @Override
    public Account createAccount(long code) {
        return Maps.getOrPutSupply(getAccounts(), code, () -> {
            AccountImpl account = new AccountImpl();
            account.setCode(code);
            return account;
        });
    }
}
