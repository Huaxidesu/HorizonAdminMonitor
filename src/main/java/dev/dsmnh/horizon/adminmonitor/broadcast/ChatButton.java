package dev.dsmnh.horizon.adminmonitor.broadcast;

import org.bukkit.entity.Player;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * 向单个玩家发送带可点击按钮的聊天行。
 *
 * <p>聊天组件依赖服务端自带的 {@code net.md_5.bungee.api.chat}，与 Bukkit 接口一起编译但不随插件打包；
 * 服务端缺少该类时退化为纯文本发送，不影响其他功能。</p>
 */
final class ChatButton {

    private ChatButton() {
    }

    /**
     * 发送一行正文，并在其后追加一个执行命令的按钮。
     *
     * @param player      接收者
     * @param line        已经转成颜色码的正文
     * @param buttonText  已经转成颜色码的按钮文字
     * @param buttonHover 已经转成颜色码的悬停提示，可为空
     * @param command     点击后执行的命令，不含前导斜杠
     * @return 是否已按组件发送
     */
    static boolean send(Player player, String line, String buttonText, String buttonHover, String command) {
        try {
            sendComponent(player, line, buttonText, buttonHover, command);
            return true;
        } catch (Throwable error) {
            return false;
        }
    }

    private static void sendComponent(Player player, String line, String buttonText,
            String buttonHover, String command) {
        TextComponent root = new TextComponent(TextComponent.fromLegacyText(line));
        if (buttonText != null && buttonText.length() > 0) {
            TextComponent button = new TextComponent(TextComponent.fromLegacyText(buttonText));
            button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + command));
            if (buttonHover != null && buttonHover.length() > 0) {
                button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        TextComponent.fromLegacyText(buttonHover)));
            }
            root.addExtra(button);
        }
        player.spigot().sendMessage(root);
    }
}
