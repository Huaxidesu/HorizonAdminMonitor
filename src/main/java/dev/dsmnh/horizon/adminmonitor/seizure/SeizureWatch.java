package dev.dsmnh.horizon.adminmonitor.seizure;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import dev.dsmnh.horizon.adminmonitor.HorizonAdminMonitor;
import dev.dsmnh.horizon.adminmonitor.util.ItemNames;

/**
 * 在 BanItem 没收物品时向全服播报，并在播报末尾附一个可点击的传送按钮。
 *
 * <p>BanItem 自身没有没收事件，也没有全服播报路径：各监听分支移除物品后只向当事人发送禁用理由。
 * 本类因此在 BanItem 之前（{@link EventPriority#LOWEST}）观察同一批玩家事件，
 * 用 BanItem 的判定接口还原「这件物品会不会被没收」，命中且配置为没收时立即播报；
 * BanItem 随后在自己的 HIGHEST 阶段完成实际移除。</p>
 *
 * <p>判定只读，不会改动玩家的任何物品。</p>
 */
public final class SeizureWatch implements Listener {

    /** 同一玩家同一物品的重复播报抑制窗口，单位毫秒。 */
    private static final long REPEAT_WINDOW_MILLIS = 2000L;

    /** 抑制窗口内最多保留的键数量，超出时整体清空。 */
    private static final int REPEAT_CACHE_LIMIT = 512;

    private final HorizonAdminMonitor plugin;
    private final BanItemBridge bridge;
    private final Map<String, Long> recent = new HashMap<String, Long>();

    public SeizureWatch(HorizonAdminMonitor plugin, BanItemBridge bridge) {
        this.plugin = plugin;
        this.bridge = bridge;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        handle(event.getPlayer(), event.getItemDrop().getItemStack(), "INV", "DROP");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(PlayerPickupItemEvent event) {
        handle(event.getPlayer(), event.getItem().getItemStack(), "INV", "PICKUP");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        handle(player, event.getCursor(), "INV");
        if (event.getSlotType() == InventoryType.SlotType.RESULT) {
            handle(player, event.getCurrentItem(), "INV", "CRAFT");
        } else {
            handle(player, event.getCurrentItem(), "INV");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (player != null && event.hasItem()) {
            handle(player, player.getItemInHand(), "USE", "INV");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwitchSlot(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        handle(player, player.getInventory().getItem(event.getNewSlot()), "HOLD", "INV");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.config().seizureEnabled() || !bridge.checksInventoryOnJoin()) {
            return;
        }
        final Player player = event.getPlayer();
        int delay = bridge.inventoryCheckDelay();
        // 先于 BanItem 自身的登录背包检查执行，播报后由 BanItem 完成移除
        Bukkit.getScheduler().scheduleSyncDelayedTask(plugin, new Runnable() {
            @Override
            public void run() {
                scanInventory(player);
            }
        }, delay > 0 ? delay - 1 : 0);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        if (!plugin.config().seizureEnabled() || !bridge.checksInventoryOnWorldChange()) {
            return;
        }
        scanInventory(event.getPlayer());
    }

    private void handle(Player player, ItemStack stack, String... flagNames) {
        if (!plugin.config().seizureEnabled() || player == null || isEmpty(stack)) {
            return;
        }
        BanItemHit hit = bridge.check(player, stack, true, flagNames);
        if (hit == null || !hit.confiscate()) {
            debug("跳过 " + player.getName() + " 的 " + stack.getType().name() + "，未命中或配置为不没收");
            return;
        }
        String signature = player.getName() + "|" + stack.getType().name() + "|" + stack.getDurability();
        if (repeated(signature)) {
            debug("跳过 " + signature + "，处于重复抑制窗口");
            return;
        }
        Map<String, String> placeholders = basePlaceholders(player);
        placeholders.put("item", displayName(stack));
        placeholders.put("amount", String.valueOf(stack.getAmount()));
        placeholders.put("reason", hit.reason());
        broadcast(plugin.config().seizureTemplate(), placeholders);
    }

    /** 扫描背包与装备栏，按件数汇总为一条播报。 */
    private void scanInventory(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        String reason = "";
        int total = 0;
        for (ItemStack stack : inventory.getContents()) {
            if (isEmpty(stack)) {
                continue;
            }
            BanItemHit hit = bridge.check(player, stack, true, "INV");
            if (hit == null || !hit.confiscate()) {
                continue;
            }
            total++;
            if (reason.length() == 0) {
                reason = hit.reason();
            }
            String name = displayName(stack);
            Integer previous = counts.get(name);
            counts.put(name, Integer.valueOf(previous == null ? 1 : previous.intValue() + 1));
        }
        for (ItemStack stack : inventory.getArmorContents()) {
            if (isEmpty(stack)) {
                continue;
            }
            BanItemHit hit = bridge.check(player, stack, true, "INV");
            if (hit == null || !hit.confiscate()) {
                continue;
            }
            total++;
            if (reason.length() == 0) {
                reason = hit.reason();
            }
            String name = displayName(stack);
            Integer previous = counts.get(name);
            counts.put(name, Integer.valueOf(previous == null ? 1 : previous.intValue() + 1));
        }
        if (total == 0) {
            debug("扫描 " + player.getName() + " 的背包未发现禁用物品");
            return;
        }
        String signature = player.getName() + "|inventory|" + total;
        if (repeated(signature)) {
            return;
        }
        Map<String, String> placeholders = basePlaceholders(player);
        placeholders.put("item", summarize(counts));
        placeholders.put("amount", String.valueOf(total));
        placeholders.put("reason", reason);
        broadcast(plugin.config().seizureInventoryTemplate(), placeholders);
    }

    /** 调试模式下记录判定过程，正常运行时不做任何输出。 */
    private void debug(String message) {
        if (!plugin.config().debug()) {
            return;
        }
        String error = bridge.lastError();
        plugin.getLogger().info("[没收] " + message + (error.length() == 0 ? "" : "（" + error + "）"));
    }

    private void broadcast(String template, Map<String, String> placeholders) {
        plugin.broadcaster().broadcastWithButton(template, placeholders, null,
                plugin.config().seizureButton(),
                plugin.config().seizureButtonHover(),
                plugin.config().seizureCommand());
    }

    private Map<String, String> basePlaceholders(Player player) {
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("player", player.getName());
        placeholders.put("world", player.getWorld().getName());
        placeholders.put("x", String.valueOf(player.getLocation().getBlockX()));
        placeholders.put("y", String.valueOf(player.getLocation().getBlockY()));
        placeholders.put("z", String.valueOf(player.getLocation().getBlockZ()));
        return placeholders;
    }

    private static String summarize(Map<String, Integer> counts) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (builder.length() > 0) {
                builder.append('、');
            }
            builder.append(entry.getKey());
            if (entry.getValue().intValue() > 1) {
                builder.append(" ×").append(entry.getValue());
            }
        }
        return builder.toString();
    }

    private boolean repeated(String signature) {
        long now = System.currentTimeMillis();
        if (recent.size() > REPEAT_CACHE_LIMIT) {
            recent.clear();
        }
        Long previous = recent.put(signature, Long.valueOf(now));
        return previous != null && now - previous.longValue() < REPEAT_WINDOW_MILLIS;
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.getType() == null || stack.getTypeId() <= 0;
    }

    private static String displayName(ItemStack stack) {
        String name = ItemNames.resolve(stack.getTypeId(), stack.getDurability());
        if (name == null || name.length() == 0) {
            return stack.getType().name();
        }
        return name;
    }
}
