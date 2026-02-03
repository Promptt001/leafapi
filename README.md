# leafapi (Paper plugin)

leafapi is a **Paper** plugin that listens for client-sent **trigger tokens** (sent by the leafhook Meteor addon) over Minecraft **plugin messaging**, then maps those tokens to **server-side actions** (Bukkit command dispatch).

> ⚠️ **Security note:** leafapi can dispatch arbitrary commands. Keep the permission gate enabled and treat your trigger table like server automation code.

## How to use

### 1) Install

1. Copy `leafapi-<version>.jar` into your server's `plugins/` folder.
2. Start the server once to generate `plugins/leafapi/config.yml`.
3. Edit `plugins/leafapi/config.yml` to define your triggers.
4. Restart the server.

### 2) Configure triggers

A trigger is a mapping from a token (or token key) to one or more commands.

Minimal example:

```yml
# plugins/leafapi/config.yml

# Must match the client addon setting.
channel: "leafhook:main"

# Recommended: keep enabled.
require-permission: true
permission-node: "leafhook.trigger"

# Token parsing
parse-args: true
arg-delimiter: "_"
max-token-length: 256
max-args: 10

# Optional: run these commands when no trigger matches.
# If you want them to run only when nothing matched, set default-only-when-unmatched: true.
default-only-when-unmatched: true
default-commands:
  - 'tellraw %player% {"text":"Unknown token.","color":"red"}'

# Trigger table
triggers:
  - id: "enderchest"
    token: "ender"
    run-as: "player"
    commands:
      - "/ec"
    grant-permissions:
      - "essentials.enderchest"

  - id: "tp-xyz"
    token: "teleport"
    run-as: "console"
    commands:
      - "/tp %player% %arg1% %arg2% %arg3%"
```

If `parse-args: true`, the server splits the incoming token by `arg-delimiter`:

- `key` = first segment (used for matching `token:`)
- `args[]` = remaining segments (available via placeholders)

Example token: `teleport_0_100_0` → `key = teleport`, `args = [0, 100, 0]`.

### 3) Test end-to-end

1. Join the server with a Fabric + Meteor client that has the leafhook addon installed.
2. Make sure your player has the configured permission node (default: `leafhook.trigger`).
3. Run one of:
   - ClickGUI → `leafhook` module → set `token` → press `send`
   - Chat: `.leafhook ender`
4. If nothing happens, temporarily enable `log-incoming-tokens: true` in config and restart.

### 4) Recommended production settings

- Keep `require-permission: true`.
- Prefer `run-as: console` for commands that require server/operator permissions.
- Avoid granting powerful permissions via `grant-permissions` unless you fully trust the token sender.
- Leave `log-incoming-tokens: false` unless you're actively troubleshooting.

## Technical breakdown

### Transport

- **Channel**: a namespaced identifier (default: `leafhook:main`)
- **Direction**: client → server plugin message

leafapi validates the channel string and falls back to `leafhook:main` if misconfigured.

### Payload format

leafapi expects a payload of:

1. `VarInt protocolVersion`
2. `String token` (UTF-8; VarInt byte-length + bytes)

The leafhook addon sends **protocol version 2**. leafapi can optionally accept a legacy **v1** via `accept-legacy-v1`.

### Trigger execution

- `match-mode: first` runs the first matching trigger; `match-mode: all` runs every matching trigger.
- `run-as: console|player` controls whether commands dispatch as the console sender or the player.
- `default-commands` can run always or only when no trigger matched (`default-only-when-unmatched`).

### Placeholders

Placeholders are expanded per command:

- `%player%` → player name
- `%raw%` → full raw token string
- `%key%` → parsed key (first segment)
- `%args%` → parsed args joined with spaces
- `%argc%` → argument count
- `%arg1%`..`%argN%` → individual args (missing args expand to empty)

Incoming tokens/args are sanitized (CR/LF removed) before replacement.

### Temporary permission grants

A trigger may specify `grant-permissions:`. leafapi attaches a temporary `PermissionAttachment` to the player while executing that trigger's commands, then removes it.

### Abuse guards

- `max-token-length` rejects overly long tokens.
- `max-args` caps placeholder expansion work.

### Building

```bash
cd leafapi
./gradlew :app:build
```

The plugin jar is produced under `leafapi/app/build/libs/`.
