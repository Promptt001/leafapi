package dev.leafapi;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * Loads config and executes commands based on received trigger tokens.
 */
public class LeafhookManager {
    public enum MatchMode { FIRST, ALL }
    public enum RunAs { CONSOLE, PLAYER }

    public static class Trigger {
        public final String id;
        public final String token;
        public final List<String> commands;

        /** Optional override. If null, the global/default run-as is used. */
        public final RunAs runAs;

        /**
         * Optional: permission nodes temporarily granted to the triggering player
         * while executing this trigger's commands (only applies when run-as=player).
         */
        public final List<String> grantPermissions;

        public Trigger(String id, String token, List<String> commands, RunAs runAs, List<String> grantPermissions) {
            this.id = id;
            this.token = token;
            this.commands = commands;
            this.runAs = runAs;
            this.grantPermissions = grantPermissions == null ? Collections.emptyList() : grantPermissions;
        }
    }

    private final JavaPlugin plugin;

    private String channel = "leafhook:main";
    private boolean requirePermission = true;
    private String permissionNode = "leafhook.trigger";
    private boolean caseSensitive = true;
    private boolean acceptLegacyV1 = false;
    private boolean logIncomingTokens = false;
    private MatchMode matchMode = MatchMode.FIRST;
    private List<String> defaultCommands = Collections.emptyList();
    private boolean defaultOnlyWhenUnmatched = false;
    private RunAs defaultRunAs = RunAs.CONSOLE;
    private boolean parseArgs = true;
    private String argDelimiter = "_";
    private int maxTokenLength = 256;
    private int maxArgs = 10;
    private List<Trigger> triggers = Collections.emptyList();

    public LeafhookManager(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public String getChannel() {
        return channel;
    }

    public int getTriggerCount() {
        return triggers == null ? 0 : triggers.size();
    }

    public boolean acceptLegacyV1() {
        return acceptLegacyV1;
    }

    public void reload() {
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        String cfgChannel = cfg.getString("channel", "leafhook:main");
        String normalizedChannel = normalizeChannel(cfgChannel);
        if (!Objects.equals(cfgChannel, normalizedChannel)) {
            plugin.getLogger().warning("[leafapi] Invalid channel '" + cfgChannel + "' - using '" + normalizedChannel + "' instead.");
        }
        this.channel = normalizedChannel;
        this.requirePermission = cfg.getBoolean("require-permission", true);
        this.permissionNode = cfg.getString("permission-node", "leafhook.trigger");
        this.caseSensitive = cfg.getBoolean("case-sensitive", true);
        this.acceptLegacyV1 = cfg.getBoolean("accept-legacy-v1", false);
        this.logIncomingTokens = cfg.getBoolean("log-incoming-tokens", false);

        String runAsStr = cfg.getString("default-run-as", "console");
        this.defaultRunAs = "player".equalsIgnoreCase(runAsStr) ? RunAs.PLAYER : RunAs.CONSOLE;

        this.parseArgs = cfg.getBoolean("parse-args", true);
        this.argDelimiter = cfg.getString("arg-delimiter", "_");
        if (argDelimiter == null || argDelimiter.isEmpty()) argDelimiter = "_";
        this.maxTokenLength = Math.max(1, cfg.getInt("max-token-length", 256));
        this.maxArgs = Math.max(0, cfg.getInt("max-args", 10));

        String mode = cfg.getString("match-mode", "first");
        this.matchMode = "all".equalsIgnoreCase(mode) ? MatchMode.ALL : MatchMode.FIRST;

        this.defaultCommands = new ArrayList<>(cfg.getStringList("default-commands"));
        this.defaultOnlyWhenUnmatched = cfg.getBoolean("default-only-when-unmatched", false);

        List<Trigger> parsed = new ArrayList<>();
        List<Map<?, ?>> triggerMaps = cfg.getMapList("triggers");
        int i = 0;
        for (Map<?, ?> raw : triggerMaps) {
            i++;
            if (raw == null) continue;

            String id = asString(raw.get("id"));
            if (id == null || id.isBlank()) id = "trigger-" + i;

            String token = asString(raw.get("token"));
            if (token == null) token = "";

            List<String> commands = asStringList(raw.get("commands"));
            if (commands.isEmpty()) commands = Collections.emptyList();

            RunAs runAs = null;
            String runAsOverride = asString(raw.get("run-as"));
            if (runAsOverride != null) {
                if ("player".equalsIgnoreCase(runAsOverride)) runAs = RunAs.PLAYER;
                else if ("console".equalsIgnoreCase(runAsOverride)) runAs = RunAs.CONSOLE;
            }

            List<String> grantPerms = asStringList(raw.get("grant-permissions"));

            parsed.add(new Trigger(id, token, commands, runAs, grantPerms));
        }
        this.triggers = parsed;

        plugin.getLogger().info("[leafapi] Loaded " + triggers.size() + " trigger(s). Channel=" + channel +
            " caseSensitive=" + caseSensitive + " acceptLegacyV1=" + acceptLegacyV1 +
            " logIncomingTokens=" + logIncomingTokens +
            " parseArgs=" + parseArgs + " delimiter='" + argDelimiter + "' defaultRunAs=" + defaultRunAs);
    }


    /**
     * Optional debug logging for received tokens. Logs every decoded token payload
     * before any permission or trigger checks so you can confirm reception.
     */
    public void maybeLogIncoming(Player player, int protocolVersion, Payload payload) {
        if (!logIncomingTokens) return;

        String name = player == null ? "<null>" : player.getName();
        String uuid = player == null ? "<null>" : String.valueOf(player.getUniqueId());

        String token = (payload == null || payload.token == null) ? "" : payload.token;
        // Keep logs readable: escape newlines, and cap extremely large payloads.
        String escaped = token.replace("\r", "\\r").replace("\n", "\\n");
        final int cap = 512;
        if (escaped.length() > cap) {
            escaped = escaped.substring(0, cap) + "...(truncated)";
        }

        String ts = DateTimeFormatter.ISO_INSTANT.format(Instant.now());
        long epochMs = System.currentTimeMillis();

        plugin.getLogger().info("[leafapi] token rx ts=" + ts +
            " epochMs=" + epochMs +
            " player=" + name + " uuid=" + uuid +
            " v=" + protocolVersion +
            " token='" + escaped + "'");
    }

    public void handle(Player player, Payload payload) {
        if (player == null || payload == null) return;

        if (requirePermission && permissionNode != null && !permissionNode.isBlank()) {
            if (!player.hasPermission(permissionNode)) return;
        }

        boolean matched = false;
        if (triggers.isEmpty()) {
            // No triggers configured; default behavior applies.
            if (!defaultOnlyWhenUnmatched || !matched) runCommands(player, "", "", Collections.emptyList(), defaultCommands, defaultRunAs, Collections.emptyList());
            return;
        }

        String rawToken = payload.token == null ? "" : payload.token;

        // Basic abuse guard: ignore absurdly large tokens.
        if (rawToken.length() > maxTokenLength) return;

        ParsedToken parsedToken = parse(rawToken);
        String key = parsedToken.key;
        List<String> args = parsedToken.args;

        String compare = caseSensitive ? key : key.toLowerCase();

        for (Trigger t : triggers) {
            String expected = t.token == null ? "" : t.token;
            String expectedCompare = caseSensitive ? expected : expected.toLowerCase();
            if (!expectedCompare.equals(compare)) continue;

            matched = true;

            runCommands(player, rawToken, key, args, t.commands, t.runAs != null ? t.runAs : defaultRunAs, t.grantPermissions);

            if (matchMode == MatchMode.FIRST) break;
        }

        // Default commands either run for every token, or only for unmatched tokens.
        if (!defaultOnlyWhenUnmatched || !matched) {
            runCommands(player, rawToken, key, args, defaultCommands, defaultRunAs, Collections.emptyList());
        }
    }

    private void runCommands(Player player, String rawToken, String key, List<String> args, List<String> commands, RunAs runAs, List<String> grantPermissions) {
        if (commands == null || commands.isEmpty()) return;

        // Enforce max args; extra args are discarded.
        if (args != null && args.size() > maxArgs) {
            args = args.subList(0, maxArgs);
        }

        // Sanitize inputs for safety: strip newlines to prevent multi-command injection in some setups.
        rawToken = sanitize(rawToken);
        key = sanitize(key);
        List<String> safeArgs = new ArrayList<>();
        if (args != null) {
            for (String a : args) safeArgs.add(sanitize(a));
        }

        String joinedArgs = String.join(" ", safeArgs);

        PermissionAttachment attachment = null;
        boolean shouldGrant = runAs == RunAs.PLAYER && grantPermissions != null && !grantPermissions.isEmpty();

        try {
            if (shouldGrant) {
                attachment = player.addAttachment(plugin);
                for (String perm : grantPermissions) {
                    if (perm == null) continue;
                    String node = perm.trim();
                    if (node.isEmpty()) continue;
                    attachment.setPermission(node, true);
                }
            }

            for (String cmd : commands) {
                if (cmd == null) continue;
                String line = cmd.trim();
                if (line.isEmpty()) continue;
                if (line.startsWith("/")) line = line.substring(1);

                // Placeholders
                line = line.replace("%player%", player.getName());
                line = line.replace("%raw%", rawToken);
                line = line.replace("%key%", key);
                line = line.replace("%args%", joinedArgs);
                line = line.replace("%argc%", Integer.toString(safeArgs.size()));

                for (int i = 0; i < safeArgs.size(); i++) {
                    line = line.replace("%arg" + (i + 1) + "%", safeArgs.get(i));
                }
                // Replace any missing %argN% with empty string for N up to maxArgs.
                for (int i = safeArgs.size(); i < maxArgs; i++) {
                    line = line.replace("%arg" + (i + 1) + "%", "");
                }

                // Final safety pass: avoid accidental multi-line command dispatch.
                line = sanitize(line);

                // Dispatch as console or player.
                if (runAs == RunAs.PLAYER) {
                    Bukkit.dispatchCommand(player, line);
                } else {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
                }
            }
        } finally {
            if (attachment != null) {
                player.removeAttachment(attachment);
            }
        }
    }


    private ParsedToken parse(String rawToken) {
        if (!parseArgs) return new ParsedToken(rawToken, Collections.emptyList());

        // Split by delimiter, but keep simple semantics.
        String[] parts = rawToken.split(java.util.regex.Pattern.quote(argDelimiter), -1);
        if (parts.length == 0) return new ParsedToken(rawToken, Collections.emptyList());

        String key = parts[0];
        List<String> args = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) args.add(parts[i]);
        return new ParsedToken(key, args);
    }

    private static String sanitize(String s) {
        if (s == null) return "";
        // Replace CR/LF with spaces; strip leading/trailing whitespace.
        return s.replace('\r', ' ').replace('\n', ' ').trim();
    }

    /**
     * Best-effort validation for Minecraft namespaced channel identifiers.
     * Bukkit routes messages by the string channel name; we just ensure it isn't blank or malformed.
     */
    private static String normalizeChannel(String raw) {
        if (raw == null) return "leafhook:main";
        String c = raw.trim();
        if (c.isEmpty()) return "leafhook:main";
        if (c.indexOf(' ') >= 0) return "leafhook:main";
        int colon = c.indexOf(':');
        if (colon <= 0 || colon == c.length() - 1) return "leafhook:main";
        return c;
    }

    private static final class ParsedToken {
        final String key;
        final List<String> args;
        ParsedToken(String key, List<String> args) {
            this.key = key == null ? "" : key;
            this.args = args == null ? Collections.emptyList() : args;
        }
    }

    private static String asString(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    @SuppressWarnings("unchecked")
    private static List<String> asStringList(Object o) {
        if (o instanceof List) {
            List<Object> list = (List<Object>) o;
            List<String> out = new ArrayList<>();
            for (Object item : list) {
                if (item == null) continue;
                out.add(String.valueOf(item));
            }
            return out;
        }
        return Collections.emptyList();
    }
}
