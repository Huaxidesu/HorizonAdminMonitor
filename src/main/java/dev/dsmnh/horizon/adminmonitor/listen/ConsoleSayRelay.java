package dev.dsmnh.horizon.adminmonitor.listen;

import java.util.Locale;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.RemoteServerCommandEvent;
import org.bukkit.event.server.ServerCommandEvent;

import dev.dsmnh.horizon.adminmonitor.util.CrossServerBroadcast;

/**
 * 把控制台与 RCON 的 {@code say} 同步到其它子服。
 *
 * <p>这类播报不经过任何插件的播报入口，只能从命令派发处取。用 Bukkit 的
 * {@link ServerCommandEvent} 比注入命令实现更稳：它由混合端在派发前统一触发，
 * 覆盖控制台与 RCON 两条来源，且不需要判断是哪个 {@code say} 实现。
 *
 * <p>只处理 {@code say}：其它命令的回执是给执行者看的，跨服广播会变成噪音。
 * 原版 {@code minecraft:say} 与 Bukkit {@code say} 都归到同一个名字上，按首个词判定即可。
 */
public final class ConsoleSayRelay implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onServerCommand(ServerCommandEvent event) {
        handle(event.getCommand());
    }

    /**
     * RCON 走的是 {@link RemoteServerCommandEvent}。
     *
     * <p>它是 {@code ServerCommandEvent} 的子类，但 Bukkit 的事件分发<b>不会</b>把子类事件
     * 投递给按父类声明的处理器（按声明的精确类型匹配）。只监听父类会漏掉全部 RCON 命令，
     * 表现为「控制台 say 能跨服、RCON say 不能」。
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRemoteServerCommand(RemoteServerCommandEvent event) {
        handle(event.getCommand());
    }

    private void handle(String command) {
        String raw = command;
        if (raw == null) return;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return;

        int space = trimmed.indexOf(' ');
        String label = (space < 0 ? trimmed : trimmed.substring(0, space)).toLowerCase(Locale.ROOT);
        // 去掉可能的命名空间前缀：minecraft:say 与 say 视为同一条命令
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        if (!"say".equals(label)) return;

        if (space < 0) return;
        String body = trimmed.substring(space + 1).trim();
        if (body.isEmpty()) return;

        CrossServerBroadcast.publish(body);
    }
}
