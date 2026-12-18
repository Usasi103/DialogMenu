# DialogMenu · Minecraft Dialog and Fullscreen Menus

Clickable native Dialogs support an [automatic background camera](docs/guides/CAMERA.md): `/dmenu open demo-camera` for orbiting or `/dmenu open demo-camera-path` for a route.

Custom item sources include ItemLoom: `source:IL:<ID>` creates viewer-aware display copies; legacy NI prefixes resolve to ItemLoom.

[Simplified Chinese](README.md) · **English**

DialogMenu combines Minecraft Dialog menus and a resource-pack fullscreen diagnostic interface in one plugin. Create player settings, NPC conversations, boss introductions, and confirmation screens with text, icons, and interactive controls.

Begin every menu file with `MenuType: dialog` or `MenuType: fullscreen`. Dialog pages are grouped under `Pages`. Fullscreen currently supports a fixed diagnostic layout; it does not automatically convert Dialog layouts. Arrange settings controls in a simple list, or use canvas coordinates to design your own layout. Bundled examples give you a starting point to copy and customize.

[Download the plugin and resource pack](https://github.com/Usasi103/DialogMenu/releases/latest) · [Configuration guide (Chinese)](docs/guides/MENU-CONFIG.md) · [Changelog (Chinese)](CHANGELOG.md)

Version 0.2.5 reuses the vanilla client's Unihex CJK glyphs while preserving menu sizes and button baselines. The unified pack no longer ships CJK atlases. Keep the public font shader hook when merging with BetterHud; see the [font and pack guide (Chinese)](docs/guides/NATIVE-FONT.md).


The native Dialog gallery offers 14 icon presets: fade, fly, zoom and bounce entrances/exits, pulse, shake, swing, spin, and floating fades. Switch presets in the dialog or use `/dmenu open demo-animation <preset-id>`. The staggered gallery defaults to 30 server ticks. Configure per-preset start/end times and speed in `animations.yml`; start stays fixed and duration scales by speed. Unchanged phases do not resend frames. Existing textures are referenced without PNG copies; shared font/shader definitions animate flat icons. Presets are reusable through the Java API. See the [animation guide (Chinese)](docs/guides/ANIMATION.md).

Canvas menus can add a `Transition` block for fade-and-slide: elements enter by `Group`, fading in and sliding from the left; the × button, page changes and opening another menu first play the exit in reverse order, while ESC closes at once. It works for bitmap sprites of any size; text appears once its group has settled. Try `/dmenu open demo-transition`; global timing and the on/off switch live in the `transition` section of `animations.yml`.

## Screenshots

In-game screenshots with Chinese menu text. Click an image to view the original.

| Boss introduction | Quest list |
| :---: | :---: |
| [![DialogMenu boss introduction with background story, combat tips, and rewards](docs/images/boss-menu.png)](https://raw.githubusercontent.com/Usasi103/DialogMenu/main/docs/images/boss-menu.png) | [![DialogMenu quest list with category filters, quest details, progress, and rewards](docs/images/quest-menu.png)](https://raw.githubusercontent.com/Usasi103/DialogMenu/main/docs/images/quest-menu.png) |
| Background story, combat tips, and rewards | Categories, pagination, and quest progress |

| Textured menu + orbiting camera | Textured menu + route camera |
| :---: | :---: |
| ![Clickable material selection, tabs, apply, discard, reset and close](docs/images/camera-orbit.gif) | ![Native Dialog page navigation and ESC with a moving route camera](docs/images/camera-path.gif) |

Captured from the matching vanilla client. The Chinese panel uses Blockbench GUI artwork; no client mod is required. Example material choices last for the menu session; connect building operations through YAML actions.

| Scrollable quest tree (in-game scroll) | Quest-tree nodes & connectors | Locked mystery `?` nodes |
| :---: | :---: | :---: |
| ![Native Dialog 44-row vertically scrollable quest tree with mouse-wheel scroll, tooltips, and footer button](docs/images/quest-tree-scroll.gif) | [![In-game capture of four-state circular node rings, lit/dim modular connectors, and active task tooltip](docs/images/quest-tree-menu.png)](https://raw.githubusercontent.com/Usasi103/DialogMenu/main/docs/images/quest-tree-menu.png) | [![In-game capture of scrolled bottom showing locked future nodes hidden as '?' without task spoilers](docs/images/quest-tree-mystery.png)](https://raw.githubusercontent.com/Usasi103/DialogMenu/main/docs/images/quest-tree-mystery.png) |
| `/dmenu open demo-quest-tree` native mouse-wheel scroll | Completed / active / next-step rings, connectors & tooltips | Further-ahead locked tasks display `?` with no spoilers |

The quest-tree screenshots and GIF above were captured directly from the vanilla Minecraft 26.3 client framebuffer (1280×720, GUI scale 2, bundled `DialogMenu-0.2.14.jar` resource pack); no client mod is required.

## What you can build

| Use case | Features |
| --- | --- |
| Player settings | Toggles, buttons, stepped sliders, dropdowns, search, and category navigation |
| Conversations and confirmations | Page navigation, conditional content, option state, and player or console commands |
| Custom canvases | Element positions, text widths, colors, and sprites; text supports font sizes from 6 to 24 and bold styling; PlaceholderAPI values can fill text, hide elements, or switch images |
| Item previews | Display vanilla or custom items with their models and hover tooltips |
| Quest list demo | Up to five entries per page, categories, details, progress, reward icons, and a completed category |

Settings menus support English and Simplified Chinese, with dark and light themes. Each player's language and theme choices are saved. Boolean options can use compact green/gray On/Off switches or full-width buttons. Stepped sliders accept clicks on the track and arrow buttons.

Dialog menus use their configured canvas dimensions. If a menu does not fit, lower GUI Scale in Minecraft's video settings.

## Included menus

| Menu | Command | Purpose |
| --- | --- | --- |
| Settings demo | `/dmenu open demo-settings` | The player settings layout with independent toggles, sliders, and dropdowns; no gameplay plugins required |
| Conversation demo | `/dmenu open demo-dialogue` | NPC dialogue and follow-up choices |
| Boss demo | `/dmenu open demo-boss` | Boss introduction, difficulty selection, and entry confirmation |
| Fullscreen demo | `/dmenu open demo-fullscreen` | Local cursor, corner buttons, clicks, and return to Dialog; configure fullscreen.yml first |
| Quest demo | `/dmenu open demo-quests` | Categories, pagination, details, and simulated reward claims |
| Scrollable quest tree | `/dmenu open demo-quest-tree` | 44-row vertically scrollable quest tree with circular node frames, modular connectors, vanilla tooltips, and `?` hiding for locked future tasks |
| Orbit / route camera | `/dmenu open demo-camera` / `/dmenu open demo-camera-path` | Textured building appearance example with material selection, tabs and automatic camera |
| Transition | `/dmenu open demo-transition` | Canvas elements fade and slide in by group; page changes and × play the exit first |

You can copy, rename, and edit every example. Boss confirmation does not spawn a boss automatically. The quest demo does not track live quest progress or award items or currency. Connect your own gameplay plugins through button actions.

Settings demo choices last for the current preview and reset when reopened. Balances are sample data. Existing server `settings` menus retain their real integrations, preferences, and default entry point.

## Installation

**DialogMenu 0.2.14** supports **Paper and vanilla client 26.3 and 26.4** in one JAR and unified resource pack (with an `overlay_26_4` shader overlay), builds and runs on Java 25, and emits Java 21 bytecode for its main source. Fullscreen menus now default to reusing the unified resource pack delivered by CraftEngine / ItemsAdder / Nexo / Oraxen (`fullscreen.yml` `use-unified-pack: true`). The older 1.21.11 / 26.2 checks remain in the [historical compatibility record](docs/development/PAPER-1.21.11.md).

The source is plain Java with bundled Keystone helpers and version-matched NMS. No separate fullscreen plugin or TorakaHud is required. Before upgrading, add `MenuType: dialog` as the first key of existing menu files; do not add it to the Version 3 global config.yml. See the [release validation record (Chinese)](RELEASE-VALIDATION.md) for tested boundaries.

1. Place the plugin JAR in your server's `plugins` directory. Version 0.1.21 and later include the matching resources and export them to `plugins/DialogMenu/resourcepack/DialogMenu-resourcepack.zip` on startup.
2. Fresh installations use `ResourcePack.Provider: Auto`. DialogMenu selects an enabled provider in this order: **CraftEngine → ItemsAdder → Nexo → Oraxen**, then installs its resources into that provider's source directory. Later starts update managed files while preserving administrator edits; conflicts are reported in the console.
3. Follow the console instructions to rebuild and send the selected provider's pack. Without these plugins, enable the exported ZIP manually or configure URL / External delivery. Copying resources does not build, host, or load a pack for players. When using BetterHud, keep its original pack and merge the menu resources into it.
4. Load the pack in the client, then open the default menu with `/dmenu` or `/settings`. Fresh installations disable load-response gating by default. Existing CraftEngine / URL / External settings and their gating preference are preserved.

Release 0.1.20 and earlier still require the separate matching resource pack and a manual merge. See the [resource-pack guide](docs/wiki/resource-pack.md) for installation paths, conflict handling, and delivery configuration.

A fresh installation creates the default configuration and seven example menus. To enable fullscreen, set pack-bind, pack-port, and a player-accessible HTTP(S) base pack-url in fullscreen.yml. The embedded fullscreen pack is offered when opening the interface and must load first. See the [fullscreen guide (Chinese)](docs/guides/FULLSCREEN.md). Existing configurations are preserved. After editing, run `/dmenu check`, then `/dmenu reload` to apply the changes. Invalid configuration leaves the previous working menu active.

## Create a menu

Save this example as `plugins/DialogMenu/menus/my-menu.yml`. Check and reload the configuration, then run `/dmenu open my-menu`. The filename is the menu ID; no separate registration is needed.

```yaml
MenuType: dialog
Version: 1
Type: settings
Title: "My Menu"
DefaultPage: appearance
Language: en_us
Theme: dark
MainMenu: [close]

Pages:
  appearance:
    Title: "Appearance"
    Layout: [theme]
    Icons:
      theme:
        Type: dropdown
        Name: "Menu theme"
        Bind: theme
        Options:
          dark: "Dark"
          light: "Light"
```

`Layout` sets the control order, and `Icons` defines content and actions. Names and descriptions accept plain text or an inline translation map keyed by `zh_cn` and `en_us`. For individual element positions and canvas skins, use `Type: canvas`; see the configuration guide for examples.

## Optional integrations

Install only the integrations your menus use.

| Integration | Purpose |
| --- | --- |
| PlaceholderAPI | Display placeholders in text or read custom toggle and option states |
| ItemLoom | Connect loot beam and beam sound settings through its LootBeam module; legacy standalone LootBeam and Ambience providers remain supported |
| Ambience | Connect sound, particle, and pickup settings; the legacy standalone PickupNotifier remains supported |
| CraftEngine | Supply custom items and optionally build and deliver the resource pack |
| ItemBridge item sources | All 39 plugin adapters in the bundled ItemBridge version, including Oraxen, ItemsAdder, SX-Item, ItemLoom, CraftEngine, MMOItems, and Nexo; no separate ItemBridge installation is needed |

Configure item sources with `Display.Material: "source:PluginID:ItemID"`. Real item previews use native Dialog item pages, and custom models need their provider's resource pack. Icons on custom canvases use font sprites. The item-source guide explains both page types and their limits.

## Commands and permissions

| Command | Description |
| --- | --- |
| `/dmenu help` | Show help, including validation and reload commands for administrators |
| `/dmenu`, `/settings` | Open the configured default menu |
| `/dmenu open <menu> [page]` | Open a specific menu or page |
| `/dmenu check` | Validate configuration without applying it |
| `/dmenu reload` | Apply valid configuration and refresh open menus |
| `/dmenu pack` | Send the configured URL pack or identify its external sender |

The main command is `/dialogmenu`, with `/dmenu` as an alias. `playersettings.use` is granted to players by default. `playersettings.admin` controls validation and reload, and defaults to operators. Permission names are retained from earlier versions so existing assignments continue to work.

## Further reading

The [documentation index (Chinese)](docs/README.md) groups configuration guides, legacy references, and development notes.

- [Settings coordinates and typography (Chinese)](docs/guides/SETTINGS-LAYOUT.md)

The detailed configuration guides below are currently written in Chinese. This English introduction includes the installation steps, a complete starter menu, integrations, and commands.

- [Menu configuration and canvas layouts](docs/guides/MENU-CONFIG.md)
- [On/Off switch styles](docs/guides/SWITCHES.md)
- [Conversation and boss templates, font settings](docs/guides/TEMPLATES.md)
- [Quest list demo](docs/guides/QUEST-DEMO.md)
- [Item sources and item pages](docs/guides/ITEM-SOURCES.md)
- [Migration from PlayerSettings](docs/guides/MIGRATION.md)
- [Resource artwork and usage scope](docs/guides/TEMPLATE-ASSETS.md)

[Validation notes](docs/development/VALIDATION.md) and [publication notes](docs/development/PUBLICATION.md) describe the development and release history. See the [changelog](CHANGELOG.md) for version history.
