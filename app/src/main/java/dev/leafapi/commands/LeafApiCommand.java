package dev.leafapi.commands;

import dev.leafapi.LeafApiPlugin;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * /leafapi admin command.
 *
 * <p>Currently supports:
 * <ul>
 *   <li>/leafapi reload</li>
 * </ul>
 */
public final class LeafApiCommand implements CommandExecutor, TabCompleter {
    private static final String ADMIN_PERMISSION = "leafapi.admin";

    private final LeafApiPlugin plugin;

    public LeafApiCommand(LeafApiPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload") || sub.equals("rl")) {
            if (!sender.hasPermission(ADMIN_PERMISSION)) {
                sender.sendMessage(ChatColor.RED + "You don't have permission (" + ADMIN_PERMISSION + ").");
                return true;
            }

            LeafApiPlugin.ReloadResult res = plugin.reloadLeafApi();
            String oldCh = res.oldChannel() == null ? "<none>" : res.oldChannel();
            String newCh = res.newChannel() == null ? "<none>" : res.newChannel();

            if (oldCh.equals(newCh)) {
                sender.sendMessage(ChatColor.GREEN + "[leafapi] Reloaded. Channel=" + newCh + " Triggers=" + res.triggerCount());
            } else {
                sender.sendMessage(ChatColor.GREEN + "[leafapi] Reloaded. Channel=" + oldCh + " -> " + newCh + " Triggers=" + res.triggerCount());
            }
            return true;
        }

        sendUsage(sender, label);
        return true;
    }

    private static void sendUsage(CommandSender sender, String label) {
        sender.sendMessage(ChatColor.YELLOW + "Usage: /" + label + " reload");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            String prefix = args[0].toLowerCase(Locale.ROOT);
            if ("reload".startsWith(prefix)) out.add("reload");
            return out;
        }
        return Collections.emptyList();
    }
}
