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
}
