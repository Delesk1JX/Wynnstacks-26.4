# WynnStacks (26.4 / 26.4.1)

An unofficial Fabric port of [Fataled's WynnStacks](https://github.com/Fataled/Wynnstacks)
to **Minecraft 26.4 and 26.4.1**. It adds a configurable client-side HUD for the
[Wynncraft](https://wynncraft.com) server: mob debuff stacks while you fight and
an optional Satsujin (Shadestepper aspect) cooldown timer.

- **Version:** 2.0+26.4
- **Minecraft:** 26.4, 26.4.1 (one jar, Java 25)
- **Side:** client only
- **Loader:** Fabric Loader >= 0.20.1, Fabric API
- **License:** MIT
- **Original author:** [Fataled](https://github.com/Fataled)
- **Port maintained by:** [Delesk1JX](https://github.com/Delesk1JX)

## What it does

### Debuff HUD
Whenever you look at a priority mob (raid bosses, notable named enemies,
training dummies, etc.), WynnStacks reads the Wynncraft text-display labels
floating above the mob, strips out unrelated lines like damage popups, and
draws a clean stack of the active debuff symbols + counts on your screen. The
HUD lingers briefly after you look away so quick target swaps don't make the
readout flicker.

You can pick which stat symbols to track (✜, ⚙, ☠, ⚔, and Wynncraft's
private-use glyphs for Marked, Poison, Tricks, Drained, Enkindled, Confusion,
Contamination, Weakness, Twilight, Vulnerable) and style each one with its
own fill color, outline color/thickness, scale, and alignment.

### Satsujin cooldown timer
A separate HUD element starts a 10s or 15s countdown when you cast Satsujin
as a Shadestepper. Detection is sound-based: the mod listens for the
`end_portal.spawn` + `enchantment_table.use` pair Wynncraft plays on cast and
confirms it by checking the targeted mob's debuff stacks. When the timer ends
it can play a finish sound (trident return) at a configurable volume.

Toggle **Aspect Lvl 2** in the config if you have the upgraded aspect
(shortens the cooldown from 15s to 10s).

### Other features
- Player IGNs are filtered out of label scans automatically (refreshed from
  the tab list once a second, only when the roster changes).
- JSON-backed config (`config/wynnstacks-config.json`), autosaved every
  ~5 minutes and on demand.
- Optional [Mod Menu](https://modrinth.com/mod/modmenu) integration.
- `/Wynnstacks Help` and `/Wynnstacks Demo` client commands.
- English and Russian (`ru_ru`) localization.

## Changes relative to upstream WynnStacks 1.21.11 (v2.0)

### Port to Minecraft 26.4 / 26.4.1
- Rewritten against the unobfuscated Minecraft 26.4.1 API (Java 25, Fabric
  Loom 1.20.2, Fabric Loader 0.20.1, Fabric API 0.170.1, Gradle 9.9.4,
  no mixins, no access wideners).
- Uses the 26.4 UI pipeline (`GuiGraphicsExtractor`, `HudElementRegistry`,
  `ContainerObjectSelectionList`, `EditBox`, `AbstractSliderButton`,
  `KeyMapping`/`KeyMappingHelper`, `SoundEventListener`, `SimpleSoundInstance`).
- A single jar supports both 26.4 and 26.4.1 (`minecraft >=26.4 <26.5`).
- Updated `fabric.mod.json`: proper description, contact/source links,
  optional Mod Menu entrypoint, and `suggests` instead of a hard dependency.

### Performance fixes (addresses `Fataled/Wynnstacks#2`)
The 1.21.11 refactor already removed the worst per-entity label parsing from
the raycast predicate. This port goes further:
- **One combined, cached label parse:** a single scan of nearby `TextDisplay`
  entities produces both the cleaned mob name and its stat lines
  (`MobLabelUtils.LabelData`). Results are cached per entity for 2 client
  ticks and invalidated by symbol/config changes, so the HUD callback (which
  runs every frame) no longer rescans labels 60+ times per second.
- **No work when the HUD is hidden:** with *Show HUD* off, the debuff raycast
  and label parsing are skipped entirely. The Satsujin timer still works
  independently.
- **Cheap raycast prefilter:** the entity search predicate now only checks
  liveness and player filtering. Text components of `TextDisplay` entities
  are stringified only after the candidate is inside the view cone, instead
  of for every label in the scan box every frame.
- **Cached styled lines:** `Component` trees for HUD lines are rebuilt only
  when the lines or the symbol/color version change, not on every frame.
- **No regex or stream allocations on hot paths:** label line splitting,
  damage-line detection, priority-name matching, the `Ns` seconds-tail check,
  and glyph styling use plain loops and `regionMatches`. `codePoints()`
  streams were removed.
- **No INFO log spam:** `removeUnrenderableChars` no longer logs every call.
- **Tab-list pattern:** rebuilt at most once per second and only when the
  roster changes (a no-match pattern is kept when empty).

### Configuration and localization
- All config-screen labels, tooltips, buttons, HUD text, and command messages
  now use translation keys (`assets/wynnstacks/lang/en_us.json`).
- Added Russian localization (`assets/wynnstacks/lang/ru_ru.json`).
- Profile names in the Colors tab are localized as well.
- Color/thickness edits in the Colors tab apply to the live HUD immediately.
- `copyFrom` now preserves `debugMode`; loading handles missing maps and
  malformed config values safely; Reset invalidates the label cache.
- Invalid hex input in the Colors tab is validated without regex.
- License and metadata brought in line with MIT everywhere (`LICENSE`,
  `fabric.mod.json`, README).

## Requirements

- Minecraft **26.4** or **26.4.1**
- Java **25**
- [Fabric Loader](https://fabricmc.net/use/) **0.20.1+**
- [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4 / 26.4.1
- Optional: [Mod Menu](https://modrinth.com/mod/modmenu) for opening the config
  screen from the mods list

## Install

1. Install Fabric Loader for Minecraft 26.4 or 26.4.1.
2. Install Fabric API matching your Minecraft version.
3. (Optional) Install Mod Menu.
4. Drop the WynnStacks `.jar` into your `mods/` folder.

## Controls and commands

| Key / command      | Default | What it does                        |
| ------------------ | ------- | ----------------------------------- |
| Open HUD Config    | `H`     | Opens the WynnStacks config screen  |
| `/Wynnstacks Help` | —       | In-chat help text                   |
| `/Wynnstacks Demo` | —       | Pushes a fake HUD readout for ~10s  |

The keybind can be rebound from Minecraft's standard Controls menu under its
own **WynnStacks** category.

## Config

The screen at `H` (or from Mod Menu) exposes:
- **General** — target distance, audio range, cone angle, ignore players.
- **Debuff HUD** — show/hide, X/Y position, scale.
- **Satsujin HUD** — show/hide, X/Y, scale, volume, Aspect Lvl 2, end sound.
- **Symbols** — per-symbol toggles; disabled ones are stripped from the HUD
  output.
- **Colors** — per-profile fill color, outline color/thickness, live swatch.

Settings are written to `config/wynnstacks-config.json` in your game
directory.

## Build from source

Requires JDK 25. From the repo root:

```sh
./gradlew build
```

The output jar lands in `build/libs/` (use the non-`-sources` jar). To launch
a dev client with the mod loaded:

```sh
./gradlew runClient
```

## Credits and license

- Original **WynnStacks** by [Fataled](https://github.com/Fataled)
  ([upstream repository](https://github.com/Fataled/Wynnstacks)).
- Minecraft 26.4 / 26.4.1 port, performance fixes, and localization by
  Delesk1JX (2026).

Licensed under the **MIT License** — see [LICENSE](LICENSE).

## AI disclosure

The upstream WynnStacks 1.21.11 codebase by Fataled is human-written and does
not contain AI-generated content. The Minecraft 26.4 / 26.4.1 port changes in
this repository (API migration, performance fixes, config-screen rewrite, and
localization integration) were written with AI assistance. The Russian
localization, this README, and some reworded UI/help strings were drafted with
AI assistance. No AI-generated textures, icons, models, or other visual assets
are included — all assets come from the original mod.

## Disclaimer

WynnStacks is not affiliated with or endorsed by Wynncraft or Mojang. It only
reads information the server already sends to your client and draws it in a
more readable form — no automation, no packet injection, no gameplay
automation.
