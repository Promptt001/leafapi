package dev.leafapi;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * leafapi plugin entrypoint.
 *
 * <p>Registers a plugin-message listener on the configured channel and dispatches
 * received tokens through {@link LeafhookManager}.
 */
public final class LeafApiPlugin extends JavaPlugin {
    private LeafhookManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        manager = new LeafhookManager(this);
        manager.reload();

        getServer().getMessenger().registerIncomingPluginChannel(
            this,
            manager.getChannel(),
            new LeafhookPluginMessageListener(manager)
        );
        getServer().getMessenger().registerOutgoingPluginChannel(this, manager.getChannel());

        getLogger().info("leafapi enabled. Channel=" + manager.getChannel());
    }

    @Override
    public void onDisable() {
        getLogger().info("leafapi disabled.");
    }
}
