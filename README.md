# leafapi (Paper plugin)

leafapi is a Paper plugin that bridges **client-side trigger tokens** (sent by the leafhook Meteor addon) into **server-side actions** (Bukkit command dispatch) via Minecraft's **plugin messaging** channel system.

This repository contains two parts:

- **leafhook** (client) — emits tokens over a namespaced plugin message channel.
- **leafapi** (server) — receives tokens, matches them against configured triggers, and dispatches the corresponding commands.

---

## Transport protocol

### Channel

- A **namespaced identifier** (e.g. `leafhook:main`).
- Must match on both client and server.
- Config key: `channel`

### Message body

leafapi expects a compact binary payload:

1. `VarInt protocolVersion`
2. `String token`  
   - encoded as: `VarInt byteLength` + UTF-8 bytes  
   - maximum accepted by default: `max-token-length` (config) for the decoded string

leafhook currently sends `protocolVersion = 2`.

### Decoder behavior

- `protocolVersion = 2` is accepted.
- `protocolVersion = 1` is rejected by default unless `accept-legacy-v1: true` is set.
- Malformed payloads are ignored (defensive behavior on the main server thread).

---

## Debug logging

For validation during setup, leafapi can log **every decoded token** that arrives over the plugin messaging channel.

- Config key: `log-incoming-tokens: true`
- Log fields: timestamp (ISO-8601 + epoch ms), player name + UUID, protocol version, token string (newlines escaped)

This logging happens **before** permission checks and trigger matching so you can confirm that the server is receiving messages even if no triggers fire.

---

## Token semantics

leafapi treats the received `token` string as either:

- **A single match key**, or
- **A key + arguments**, if `parse-args: true`

When `parse-args: true`, the token is split by `arg-delimiter`:

- `key` = first segment
- `args[]` = remaining segments (up to `max-args`)

Matching uses `key` (not the raw token), with optional case folding controlled by `case-sensitive`.

---

## Trigger execution model

### Trigger matching

- `triggers` is an ordered list.
- When a trigger's `token` matches the parsed `key`, its command list is executed.
- If multiple triggers match, behavior is controlled by `match-mode`:
  - `first`: stop after the first match
  - `all`: run every matching trigger

### Fallback commands

- `default-commands` can be configured as a fallback action set.
- If `default-only-when-unmatched: true`, defaults run only when no trigger matched.
- The default config uses `/tellraw` to notify the player in red when a token is unrecognized.

### Command dispatch context

Each trigger executes its `commands` either as:

- `console` (default): `Bukkit.getConsoleSender()`
- `player`: the triggering player object

The dispatch context can be overridden per-trigger with `run-as`.

### Placeholder expansion

Before dispatch, leafapi expands placeholders inside each command:

- `%player%` — triggering player name
- `%raw%` — raw token string as received
- `%key%` — parsed key
- `%args%` — args joined with spaces
- `%argc%` — number of parsed args
- `%arg1%..%argN%` — positional args (missing args expand to empty string)

Leading `/` is optional; it is stripped.

### Temporary permission grants (player dispatch only)

If a trigger runs as `player`, you may set:

- `grant-permissions: [ "node.a", "node.b", ... ]`

leafapi will attach these permissions to the triggering player **only for the duration of this trigger's command dispatch**, then remove them.

This is intended for player-context commands that require a permission node but must execute with the player's identity.

---

## Security model

leafapi can dispatch arbitrary commands. Treat this as a privileged automation bridge.

By default, a player must have:

- `leafhook.trigger`

This check is controlled by:

- `require-permission`
- `permission-node`

If you disable the permission gate, any player capable of sending plugin messages on the configured channel can attempt to trigger actions.

---

## Installation

### Requirements

- Paper (or a compatible fork)
- A Java runtime compatible with your Paper build
- A leafhook-capable client (Meteor Client + leafhook addon)

### Install steps

1. Build the jar (or use your own CI artifact).
2. Copy the jar into `plugins/`.
3. Start the server once to generate `plugins/leafapi/config.yml`.
4. Configure `plugins/leafapi/config.yml`.
5. Restart the server.

---

## Building

From the repository root:

```bash
cd leafapi
./gradlew :app:build
```

Output:

- `leafapi/app/build/libs/leafapi-<version>.jar`

---

## Configuration reference

`plugins/leafapi/config.yml`:

- `channel` (string) — plugin message channel identifier.
- `require-permission` (bool)
- `permission-node` (string)
- `case-sensitive` (bool)
- `accept-legacy-v1` (bool)
- `log-incoming-tokens` (bool)
- `parse-args` (bool)
- `arg-delimiter` (string)
- `max-token-length` (int)
- `max-args` (int)
- `default-run-as` (`console|player`)
- `default-commands` (list of strings)
- `default-only-when-unmatched` (bool)
- `match-mode` (`first|all`)
- `triggers` (list)

Trigger object shape:

- `id` (string, optional)
- `token` (string)
- `run-as` (`console|player`, optional)
- `grant-permissions` (list of strings, optional; only applied when `run-as: player`)
- `commands` (list of strings)

---

## Troubleshooting

- **No actions run**
  - Verify the client and server `channel` values match exactly.
  - Verify the player has the configured permission node (default: `leafhook.trigger`).
  - Verify `triggers` is non-empty or `default-commands` is configured.
  - Enable `log-incoming-tokens: true` to confirm the server is receiving tokens and see which player sent them.

- **Trigger matches but command behavior is wrong**
  - Confirm whether the trigger runs as `console` or `player`.
  - If using placeholders, confirm your delimiter and argument count.

- **Intermittent behavior**
  - Confirm `max-token-length` and `max-args` are large enough for your token scheme.
  - Confirm `case-sensitive` matches how your client emits tokens.
