package dev.leafapi;

import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.IOException;

/**
 * Receives a plugin message from the client addon and dispatches to {@link LeafhookManager}.
 */
public class LeafhookPluginMessageListener implements PluginMessageListener {
    private final LeafhookManager manager;
    private final String expectedChannel;

    public LeafhookPluginMessageListener(LeafhookManager manager, String expectedChannel) {
        this.manager = manager;
        this.expectedChannel = expectedChannel;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        // Shouldn't be needed (Bukkit routes by registered channel), but makes the listener
        // resilient to edge cases and future refactors.
        if (expectedChannel != null && !expectedChannel.equals(channel)) return;

        try {
            PayloadCodec.Decoded decoded = PayloadCodec.decode(message);
            int v = decoded.version();
            manager.maybeLogIncoming(player, v, decoded.payload());
            if (v == 2 || (v == 1 && manager.acceptLegacyV1())) {
                manager.handle(player, decoded.payload());
            }
        } catch (IOException ignored) {
            // Ignore malformed messages
        } catch (Throwable ignored) {
            // Defensive: never let a bad payload crash the main thread.
        }
    }
}
