# No-UI Mod

A Minecraft mod built with [Fabric](https://fabricmc.net/).

- Minecraft: 26.3
- Fabric Loader: 0.20.1
- Fabric API: 0.167.0+26.3
- Java: 25+

## Commands

| Command | What it does |
| --- | --- |
| `./gradlew runClient` | Launches Minecraft with the mod loaded |
| `./gradlew runServer` | Launches a dedicated server with the mod |
| `./gradlew build` | Builds the mod jar into `build/libs/` |
| `./gradlew genSources` | Decompiles Minecraft so you can read its code in your IDE |

## Layout

- `src/main/java`: code that runs on both client and server (items, blocks, game logic)
- `src/client/java`: client-only code (rendering, screens, keybinds)
- `src/main/resources/fabric.mod.json`: mod metadata (name, id, entrypoints)
- `src/main/resources/assets/nouimod/`: textures, models, lang files
- `gradle.properties`: version numbers (see https://fabricmc.net/develop to update)

## Libraries

| Library | How it's used | Shipped to players? |
| --- | --- | --- |
| Fabric API | Core hooks: block-click events, networking, rendering helpers | Required dependency |
| Jade | Optional integration: HUD tooltip showing a station's contents and progress | No, optional (`suggests`) |
| JEI | Optional integration: shows our in-world recipes in a recipe viewer | No, optional (`suggests`) |
| Mod Menu | In-game mod list, dev only | No |

Versions live in `gradle.properties`; the dependency lines are in `build.gradle`.

## Docs

- Fabric docs: https://docs.fabricmc.net/
- Fabric wiki: https://wiki.fabricmc.net/
