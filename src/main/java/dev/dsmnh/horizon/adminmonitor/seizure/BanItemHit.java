package dev.dsmnh.horizon.adminmonitor.seizure;

/** BanItem 的判定结果：命中时携带禁用理由以及是否会没收物品。 */
public final class BanItemHit {

    private final String reason;
    private final boolean confiscate;

    BanItemHit(String reason, boolean confiscate) {
        this.reason = reason;
        this.confiscate = confiscate;
    }

    public String reason() {
        return reason == null ? "" : reason;
    }

    public boolean confiscate() {
        return confiscate;
    }
}
