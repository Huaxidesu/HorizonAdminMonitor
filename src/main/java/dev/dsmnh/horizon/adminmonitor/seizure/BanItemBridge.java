package dev.dsmnh.horizon.adminmonitor.seizure;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import dev.dsmnh.horizon.adminmonitor.HorizonAdminMonitor;

/**
 * 通过反射调用 BanItem 的判定接口。
 *
 * <p>本插件编译期不依赖 BanItem，运行期按插件实例的类加载器取类；
 * BanItem 未安装或接口不匹配时 {@link #create} 返回 {@code null}，调用方据此停用没收播报。</p>
 *
 * <p>判定参数与 BanItem 自身监听器保持一致，过程只读，不会移除任何物品。</p>
 */
public final class BanItemBridge {

    private final Plugin banItem;
    private final Object itemCheck;
    private final Object itemManager;
    private final Object permissionMan;
    private final Method checkExist;
    private final Method checkExistInNbt;
    private final Method getWorldTypeItem;
    private final Method createKey;
    private final Method hasHighPermission;
    private final Method isRemoveItemFromNbt;
    private final Method getInt;
    private final Field resultFind;
    private final Field resultData;
    private final Method dataReason;
    private final Method dataConfiscate;
    private final Class<?> flagArrayType;
    private final Map<String, Object> flags = new HashMap<String, Object>();
    private final Map<String, Object> keys = new HashMap<String, Object>();
    private Object cachedConfig;
    private String lastError = "";

    private BanItemBridge(Plugin banItem, Object itemCheck, Object itemManager, Object permissionMan,
            Method checkExist, Method checkExistInNbt, Method getWorldTypeItem, Method createKey,
            Method hasHighPermission, Method isRemoveItemFromNbt, Method getInt,
            Field resultFind, Field resultData, Method dataReason, Method dataConfiscate,
            Class<?> flagArrayType, Map<String, Object> flags) {
        this.banItem = banItem;
        this.itemCheck = itemCheck;
        this.itemManager = itemManager;
        this.permissionMan = permissionMan;
        this.checkExist = checkExist;
        this.checkExistInNbt = checkExistInNbt;
        this.getWorldTypeItem = getWorldTypeItem;
        this.createKey = createKey;
        this.hasHighPermission = hasHighPermission;
        this.isRemoveItemFromNbt = isRemoveItemFromNbt;
        this.getInt = getInt;
        this.resultFind = resultFind;
        this.resultData = resultData;
        this.dataReason = dataReason;
        this.dataConfiscate = dataConfiscate;
        this.flagArrayType = flagArrayType;
        this.flags.putAll(flags);
    }

    /** 建立反射桥；BanItem 不存在或接口不匹配时返回 {@code null}。 */
    public static BanItemBridge create(HorizonAdminMonitor plugin) {
        Plugin banItem = Bukkit.getPluginManager().getPlugin("BanItem");
        if (banItem == null) {
            return null;
        }
        try {
            ClassLoader loader = banItem.getClass().getClassLoader();
            Class<?> itemCheckClass = loader.loadClass("cc.bukkitPlugin.banitem.check.ItemCheck");
            Class<?> itemManagerClass = loader.loadClass("cc.bukkitPlugin.banitem.manager.ItemManager");
            Class<?> permissionManClass = loader.loadClass("cc.bukkitPlugin.banitem.manager.PermissionMan");
            Class<?> worldItemListClass = loader.loadClass("cc.bukkitPlugin.banitem.check.itemlist.WorldItemList");
            Class<?> noCaseKeyClass = loader.loadClass("cc.bukkitPlugin.banitem.util.NoCaseKey");
            Class<?> flagClass = loader.loadClass("cc.bukkitPlugin.banitem.api.Flag");
            Class<?> resultClass = loader.loadClass("cc.bukkitPlugin.banitem.check.CheckResult");
            Class<?> dataClass = loader.loadClass("cc.bukkitPlugin.banitem.check.datanode.BanData");
            Class<?> flagArrayType = Array.newInstance(flagClass, 0).getClass();

            Method getManager = banItem.getClass().getMethod("getManager", Class.class);
            Object itemCheck = getManager.invoke(banItem, itemCheckClass);
            Object itemManager = getManager.invoke(banItem, itemManagerClass);
            Object permissionMan = getManager.invoke(banItem, permissionManClass);
            if (itemCheck == null || itemManager == null || permissionMan == null) {
                return null;
            }

            Map<String, Object> flags = new HashMap<String, Object>();
            Object[] constants = flagClass.getEnumConstants();
            if (constants == null) {
                return null;
            }
            for (Object constant : constants) {
                flags.put(((Enum<?>) constant).name(), constant);
            }

            return new BanItemBridge(banItem, itemCheck, itemManager, permissionMan,
                    itemCheckClass.getMethod("checkExist", Player.class, ItemStack.class, worldItemListClass, flagArrayType),
                    itemCheckClass.getMethod("checkExistInNBT", Player.class, ItemStack.class, worldItemListClass, flagArrayType),
                    itemManagerClass.getMethod("getWorldTypeItem", noCaseKeyClass),
                    noCaseKeyClass.getMethod("create", String.class),
                    permissionManClass.getMethod("hasHighPermission", Player.class, flagArrayType),
                    itemCheckClass.getMethod("isRemoveItemFromNBT"),
                    banItem.getClass().getMethod("getConfig").getReturnType().getMethod("getInt", String.class, int.class),
                    resultClass.getField("mFind"),
                    resultClass.getField("mCheckedData"),
                    dataClass.getMethod("getReason"),
                    dataClass.getMethod("isConfiscate"),
                    flagArrayType,
                    flags);
        } catch (Throwable error) {
            plugin.getLogger().info("读取 BanItem 判定接口失败，没收播报停用：" + error);
            return null;
        }
    }

    /**
     * 判定一件物品在指定 Flag 组合下是否会被 BanItem 没收。
     *
     * @param player    持有者
     * @param stack     待判定的物品
     * @param gate      是否先按免检查权限放行（与 BanItem 各监听分支的入口判断一致）
     * @param flagNames 与 BanItem 同一处监听分支使用的 Flag 名称
     * @return 命中且会没收时返回结果，否则返回 {@code null}
     */
    public BanItemHit check(Player player, ItemStack stack, boolean gate, String... flagNames) {
        Object flagArray = flagArray(flagNames);
        if (player == null || stack == null || stack.getType() == null || flagArray == null) {
            return null;
        }
        if (gate && permitted(player, flagArray)) {
            return null;
        }
        Object worldItems = worldItems(player);
        if (worldItems == null) {
            return null;
        }
        BanItemHit hit = toHit(invoke(checkExist, itemCheck, player, stack, worldItems, flagArray));
        if (hit != null) {
            return hit;
        }
        BanItemHit nbtHit = toHit(invoke(checkExistInNbt, itemCheck, player, stack, worldItems, flagArray));
        if (nbtHit != null && nbtHit.confiscate() && removeItemFromNbt()) {
            // 配置为只剥离 NBT 时物品仍留在玩家身上，不构成没收
            return new BanItemHit(nbtHit.reason(), false);
        }
        return nbtHit;
    }

    /** 与 BanItem 的 {@code PermissionMan.hasHighPermission} 一致的免检查判定。 */
    public boolean hasHighPermission(Player player, String... flagNames) {
        Object flagArray = flagArray(flagNames);
        return player != null && flagArray != null && permitted(player, flagArray);
    }

    /** BanItem 是否在玩家登录后检查背包。 */
    public boolean checksInventoryOnJoin() {
        return configBoolean("BanItem.CheckInvWhenPlayerJoin", true);
    }

    /** BanItem 是否在玩家切换世界时检查背包。 */
    public boolean checksInventoryOnWorldChange() {
        return configBoolean("BanItem.CheckInvWhenChangeWorld", true);
    }

    /** 玩家登录后触发背包检查的延迟，取自 BanItem 自身配置。 */
    public int inventoryCheckDelay() {
        int delay = configInt("BanItem.CheckInvDelayTicks", 50);
        return delay < 0 ? 0 : delay;
    }

    private boolean configBoolean(String key, boolean fallback) {
        try {
            Object config = config();
            Method getBoolean = config.getClass().getMethod("getBoolean", String.class, boolean.class);
            return ((Boolean) getBoolean.invoke(config, key, Boolean.valueOf(fallback))).booleanValue();
        } catch (Throwable error) {
            return fallback;
        }
    }

    private int configInt(String key, int fallback) {
        try {
            return ((Integer) getInt.invoke(config(), key, Integer.valueOf(fallback))).intValue();
        } catch (Throwable error) {
            return fallback;
        }
    }

    private Object config() throws Exception {
        if (cachedConfig == null) {
            cachedConfig = banItem.getClass().getMethod("getConfig").invoke(banItem);
        }
        return cachedConfig;
    }

    private boolean removeItemFromNbt() {
        try {
            return ((Boolean) isRemoveItemFromNbt.invoke(itemCheck)).booleanValue();
        } catch (Throwable error) {
            return false;
        }
    }

    private boolean permitted(Player player, Object flagArray) {
        try {
            return ((Boolean) hasHighPermission.invoke(permissionMan, player, flagArray)).booleanValue();
        } catch (Throwable error) {
            return false;
        }
    }

    private Object worldItems(Player player) {
        try {
            String world = player.getWorld().getName();
            Object key = keys.get(world);
            if (key == null) {
                key = createKey.invoke(null, world);
                if (key == null) {
                    return null;
                }
                keys.put(world, key);
            }
            return getWorldTypeItem.invoke(itemManager, key);
        } catch (Throwable error) {
            lastError = "读取世界禁用清单失败：" + error;
            return null;
        }
    }

    private Object flagArray(String... flagNames) {
        if (flagNames == null || flagNames.length == 0) {
            return null;
        }
        Object array = Array.newInstance(flagArrayType.getComponentType(), flagNames.length);
        for (int index = 0; index < flagNames.length; index++) {
            Object flag = flags.get(flagNames[index]);
            if (flag == null) {
                return null;
            }
            Array.set(array, index, flag);
        }
        return array;
    }

    /** 最近一次判定失败的原因，供调试日志输出；判定成功时为空串。 */
    public String lastError() {
        return lastError;
    }

    private Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (Throwable error) {
            lastError = method.getName() + " 调用失败：" + error;
            return null;
        }
    }

    private BanItemHit toHit(Object result) {
        if (result == null) {
            return null;
        }
        try {
            if (!((Boolean) resultFind.get(result)).booleanValue()) {
                return null;
            }
            Object data = resultData.get(result);
            if (data == null) {
                return null;
            }
            String reason = (String) dataReason.invoke(data);
            boolean confiscate = ((Boolean) dataConfiscate.invoke(data)).booleanValue();
            return new BanItemHit(reason, confiscate);
        } catch (Throwable error) {
            lastError = "读取判定结果失败：" + error;
            return null;
        }
    }
}
