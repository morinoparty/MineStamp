# MineStamp

A Paper plugin that lets players show emoji stamps above their heads in Minecraft.

https://github.com/user-attachments/assets/53124092-2dfc-4fe9-9ea2-6cdfc40487ea

- 📖 Documentation: [minestamp.plugin.morino.party](https://minestamp.plugin.morino.party/)
- 📦 Download: [Modrinth](https://modrinth.com/plugin/MineStamp)

## ✨ Features

- **Emoji stamps** — `/stamp :thinking-face:` shows an emoji above your head, visible to nearby players. Almost all Unicode emoji are supported, rendered from [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji).
- **Image stamps** — server admins can add their own PNG/JPG images as stamps.
- **Boop** — `/boop <player> <stamp>` makes small emojis float up around another player.
- **Tickets** — players unlock stamps with roulette tickets or tickets for a specific stamp. Tickets are signed with a server key pair.
- **Multi-server support** — store stamp images and player data in S3-compatible object storage (AWS S3, MinIO, Cloudflare R2, ...) and share them across servers.
- **HTTP API** — with [MineAuth](https://github.com/morinoparty/MineAuth) installed, stamp data is available over an HTTP API.
- **Localization** — messages and emoji names in English and Japanese.

## 📋 Requirements

- [Paper](https://papermc.io/) server running Java 25
- [PacketEvents](https://modrinth.com/plugin/packetevents) (required)
- [MineAuth](https://github.com/morinoparty/MineAuth) (optional, for the HTTP API)
- Internet access on first startup: Paper downloads the plugin's libraries from Maven Central, and MineStamp downloads the emoji font.

## 🚀 Quick start

1. Put `MineStamp.jar` and PacketEvents into the server's `plugins/` folder and start the server.
2. Run `/minestamp generate keyPair` to create the key pair used to sign tickets.
3. In game, try `/stamp :sleeping-face:`.

See the [admin guide](https://minestamp.plugin.morino.party/admin) for configuration, storage settings and multi-server setup.

## 💬 Commands

| Command | Description |
| --- | --- |
| `/stamp <stamp>` (`/st`) | Show a stamp above your head |
| `/boop <player> <stamp>` | Boop another player with a stamp |
| `/minestamp list` | List your stamps, most used first |
| `/minestamp help` | Show help |
| `/minestamp advance <stamp> [time] [size] [particleSize] [accuracy]` | Show a stamp with custom parameters |
| `/minestamp generate keyPair` | Generate the key pair for tickets |
| `/minestamp publish roulette` | Create a roulette ticket |
| `/minestamp publish unique <stamp>` | Create a ticket for a specific stamp |
| `/minestamp reload` | Reload the config and stamp images |
| `/minestamp purge` | Remove emojis that can no longer be rendered from player data |

Permissions and details are in the [documentation](https://minestamp.plugin.morino.party/).

## 🛠️ Building

Requires JDK 25. [Task](https://taskfile.dev/) is optional.

```sh
./gradlew build      # or: task build
./gradlew runServer  # start a test server with the plugin (or: task run)
```

The plugin JAR is written to `build/libs/`.

The documentation site lives in [`docs/`](docs/) (`task docs` to start it locally).

## 📄 License

Written in 2022-2026 by Nikomaru. No Rights Reserved.

To the extent possible under law, Nikomaru has waived all copyright and related or neighboring rights to MineStamp. This work is published from: Japan.
You should have received a copy of the CC0 Public Domain Dedication along with this software. If not, see [http://creativecommons.org/publicdomain/zero/1.0/](http://creativecommons.org/publicdomain/zero/1.0/).

This plugin uses emoji assets from [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji) (via [fluent-emoji-webfont](https://github.com/tetunori/fluent-emoji-webfont)), which are under the MIT License.
