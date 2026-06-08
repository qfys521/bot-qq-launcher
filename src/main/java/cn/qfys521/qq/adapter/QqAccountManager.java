package cn.qfys521.qq.adapter;

import cn.chuanwise.xiaoming.account.Account;
import cn.chuanwise.xiaoming.account.AccountImpl;
import cn.chuanwise.xiaoming.account.AccountManagerImpl;
import cn.chuanwise.xiaoming.bot.XiaoMingBot;

/**
 * QQ 频道账号管理器。
 * 覆盖 createAccount()，跳过 Mirai Contact 查找获取用户昵称。
 */
public class QqAccountManager extends AccountManagerImpl {

    public QqAccountManager(XiaoMingBot bot) {
        super();
        setXiaoMingBot(bot);
    }

    /**
     * 返回可修改的内部 Map（父类 getAccounts() 返回不可修改视图）。
     */
    @Override
    public java.util.Map<Long, Account> getAccounts() {
        try {
            java.lang.reflect.Field f = cn.chuanwise.xiaoming.account.AccountManagerImpl.class
                    .getDeclaredField("accounts");
            f.setAccessible(true);
            return (java.util.Map<Long, Account>) f.get(this);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Account createAccount(long code) {
        java.util.Map<Long, Account> map = getAccounts();
        Account existing = map.get(code);
        if (existing != null) return existing;
        AccountImpl account = new AccountImpl();
        account.setCode(code);
        map.put(code, account);
        return account;
    }
}
