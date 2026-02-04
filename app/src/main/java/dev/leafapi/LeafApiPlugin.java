package dev.leafapi;

import org.bukkit.plugin.java.JavaPlugin;

import org.bukkit.command.PluginCommand;

import java.util.Objects;

/**
 * leafapi plugin entrypoint.
 *
 * <p>Registers a plugin-message listener on the configured channel and dispatches
 * received tokens through {@link LeafhookManager}.
 */
public final class LeafApiPlugin extends JavaPlugin {
    private LeafhookManager manager;
    private String registeredChannel;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        manager = new LeafhookManager(this);
        manager.reload();

        // Register plugin messaging on the configured channel.
        registeredChannel = manager.getChannel();

        getServer().getMessenger().registerIncomingPluginChannel(
            this,
            registeredChannel,
            new LeafhookPluginMessageListener(manager, registeredChannel)
        );
        getServer().getMessenger().registerOutgoingPluginChannel(this, registeredChannel);

        // Admin command(s)
        PluginCommand cmd = getCommand("leafapi");
        if (cmd != null) {
            dev.leafapi.commands.LeafApiCommand exec = new dev.leafapi.commands.LeafApiCommand(this);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        } else {
            getLogger().warning("[leafapi] Command 'leafapi' is not defined in plugin.yml; reload command will be unavailable.");
        }

        getLogger().info("leafapi enabled. Channel=" + registeredChannel);
    }

    @Override
    public void onDisable() {
        // Unregister channels to keep /reload and plugin restarts clean.
        if (registeredChannel != null) {
            getServer().getMessenger().unregisterIncomingPluginChannel(this, registeredChannel);
            getServer().getMessenger().unregisterOutgoingPluginChannel(this, registeredChannel);
        }
        getLogger().info("leafapi disabled.");
    }

    /**
     * Reloads config + trigger table and rebinds the plugin-message channel if it changed.
     *
     * <p>Thread-safety: Bukkit calls commands on the main thread; we synchronize defensively
     * to keep channel unregistration/registration consistent.
     */
    public synchronized ReloadResult reloadLeafApi() {
        String oldChannel = registeredChannel;
        manager.reload();

        String newChannel = manager.getChannel();
        if (!Objects.equals(oldChannel, newChannel)) {
            // Rebind plugin messaging to the new channel.
            if (oldChannel != null) {
                getServer().getMessenger().unregisterIncomingPluginChannel(this, oldChannel);
                getServer().getMessenger().unregisterOutgoingPluginChannel(this, oldChannel);
            }

            registeredChannel = newChannel;
            getServer().getMessenger().registerIncomingPluginChannel(
                this,
                registeredChannel,
                new LeafhookPluginMessageListener(manager, registeredChannel)
            );
            getServer().getMessenger().registerOutgoingPluginChannel(this, registeredChannel);
        }

        return new ReloadResult(oldChannel, registeredChannel, manager.getTriggerCount());
    }

    public record ReloadResult(String oldChannel, String newChannel, int triggerCount) {}
}
