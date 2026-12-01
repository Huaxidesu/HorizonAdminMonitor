package dev.dsmnh.horizon.adminmonitor.broadcast;

import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import dev.dsmnh.horizon.adminmonitor.HorizonAdminMonitor;
import dev.dsmnh.horizon.adminmonitor.PluginConfig;
import dev.dsmnh.horizon.adminmonitor.util.Texts;

/** 把播报投递给在线玩家、控制台与审计日志。 */
public final class Broadcaster {

    private final HorizonAdminMonitor plugin;

    public Broadcaster(HorizonAdminMonitor plugin) {
        this.plugin = plugin;
    }

    /**
     * 发送纯文本播报。
     *
     * @param template     播报模板
     * @param placeholders 占位符
     * @param actor        触发者，非空时按配置跳过本人；为 {@code null} 时发给所有人
     */
    public void broadcast(String template, Map<String, String> placeholders, Player actor) {
        PluginConfig config = plugin.config();
        String body = apply(template == null ? "" : template, placeholders);
        String line = Texts.color(config.prefix() + body);
        String plain = ChatColor.stripColor(line);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (shouldSkip(config, actor, online)) {
                continue;
            }
            online.sendMessage(line);
        }
        Bukkit.getConsoleSender().sendMessage(plain);
        plugin.getLogger().info("[播报] " + plain);
    }

    /**
     * 发送带可点击按钮的播报。按钮在聊天行末尾，点击后由服务端执行指定命令。
     *
     * @param template     播报模板
     * @param placeholders 占位符
     * @param actor        触发者，非空时按配置跳过本人；为 {@code null} 时发给所有人
     * @param buttonText   按钮文字，若为空则退化为纯文本播报
     * @param buttonHover  悬停提示，可为空
     * @param command      点击后执行的命令，不含前导斜杠
     */
    public void broadcastWithButton(String template, Map<String, String> placeholders, Player actor,
            String buttonText, String buttonHover, String command) {
        PluginConfig config = plugin.config();
        String body = apply(template == null ? "" : template, placeholders);
        String line = Texts.color(config.prefix() + body);
        String plain = ChatColor.stripColor(line);
        String text = buttonText == null ? "" : Texts.color(buttonText);
        String hover = Texts.color(apply(buttonHover == null ? "" : buttonHover, placeholders));
        String cleanCommand = stripLeadingSlash(apply(command == null ? "" : command, placeholders));
        boolean clickable = text.length() > 0 && cleanCommand.length() > 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (shouldSkip(config, actor, online)) {
                continue;
            }
            if (clickable && ChatButton.send(online, line, text, hover, cleanCommand)) {
                continue;
            }
            online.sendMessage(line + (clickable ? " " + text : ""));
        }
        String consoleLine = clickable ? plain + " " + ChatColor.stripColor(text) : plain;
        Bukkit.getConsoleSender().sendMessage(consoleLine);
        plugin.getLogger().info("[播报] " + consoleLine);
    }

    private static boolean shouldSkip(PluginConfig config, Player actor, Player online) {
        return !config.debug() && actor != null && online.getUniqueId().equals(actor.getUniqueId());
    }

    private static String stripLeadingSlash(String command) {
        String result = command == null ? "" : command.trim();
        while (result.startsWith("/")) {
            result = result.substring(1);
        }
        return result;
    }

    /** 把模板中的 {@code %key%} 替换为对应取值。 */
    static String apply(String template, Map<String, String> placeholders) {
        String result = template == null ? "" : template;
        if (placeholders == null) {
            return result;
        }
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            String value = entry.getValue();
            result = result.replace("%" + entry.getKey() + "%", value == null ? "" : value);
        }
        return result;
    }
}
