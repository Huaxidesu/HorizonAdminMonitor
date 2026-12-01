package dev.dsmnh.horizon.adminmonitor.command;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import dev.dsmnh.horizon.adminmonitor.HorizonAdminMonitor;

/** {@code /hadmin} 命令：重新加载配置，以及播报按钮使用的传送子命令。 */
public final class AdminCommand implements CommandExecutor, TabCompleter {

    private static final String PERMISSION = "horizonadminmonitor.admin";
    private static final String TP_PERMISSION = "horizonadminmonitor.tp";
    private static final String RELOAD = "reload";
    private static final String TP = "tp";

    private final HorizonAdminMonitor plugin;

    public AdminCommand(HorizonAdminMonitor plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && RELOAD.equalsIgnoreCase(args[0])) {
            return reload(sender, label);
        }
        if (args.length == 2 && TP.equalsIgnoreCase(args[0])) {
            return teleport(sender, args[1]);
        }
        sender.sendMessage("用法：/" + label + " reload");
        sender.sendMessage("　　　/" + label + " tp <玩家>");
        return true;
    }

    private boolean reload(CommandSender sender, String label) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("缺少权限 " + PERMISSION);
            return true;
        }
        plugin.reload();
        sender.sendMessage("[HorizonAdminMonitor] 配置已重新加载");
        return true;
    }

    private boolean teleport(CommandSender sender, String targetName) {
        if (!sender.hasPermission(TP_PERMISSION)) {
            sender.sendMessage("缺少权限 " + TP_PERMISSION);
            return true;
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage("只有玩家可以传送到现场");
            return true;
        }
        Player player = (Player) sender;
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null || !target.isOnline()) {
            player.sendMessage("[HorizonAdminMonitor] 玩家 " + targetName + " 不在线");
            return true;
        }
        player.teleport(target);
        player.sendMessage("[HorizonAdminMonitor] 已传送到 " + target.getName());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<String>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            if (sender.hasPermission(PERMISSION) && RELOAD.startsWith(prefix)) {
                completions.add(RELOAD);
            }
            if (sender.hasPermission(TP_PERMISSION) && TP.startsWith(prefix)) {
                completions.add(TP);
            }
            return completions;
        }
        if (args.length == 2 && TP.equalsIgnoreCase(args[0]) && sender.hasPermission(TP_PERMISSION)) {
            String prefix = args[1].toLowerCase();
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase().startsWith(prefix)) {
                    completions.add(online.getName());
                }
            }
        }
        return completions;
    }
}
