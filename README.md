![Effectification](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/banner.webp)

<p align="center">
<a href="https://www.curseforge.com/minecraft/mc-mods/effectification"><img src="https://raw.githubusercontent.com/UtherHel/assets/main/buttons/curseforge.webp" alt="CurseForge" height="40"></a>
<a href="https://modrinth.com/mod/effectification"><img src="https://raw.githubusercontent.com/UtherHel/assets/main/buttons/modrinth.webp" alt="Modrinth" height="40"></a>
<a href="https://github.com/UtherHel/effectification"><img src="https://raw.githubusercontent.com/UtherHel/assets/main/buttons/github.webp" alt="GitHub" height="40"></a>
</p>

**Bleeding is bleeding.** Three mods add Bleeding, two add Stun, and each checks only its own: an immunity from one does nothing against another, and two of them stack on the same mob. Effectification turns an effect of one mod into the matching effect of another, so every mod sees one and the same effect.

Minecraft versions:
- Fabric: 1.20.1 and 1.20.4 - 26.3
- Forge: 1.20.1
- NeoForge: 1.20.4 - 1.20.6, 1.21.1 - 1.21.5 and 1.21.7 - 26.3

Install Effectification 2.2.0 or newer on the server and on every client: on Forge and NeoForge, a player with an incompatible version can't join. Fabric needs Fabric API. For single player, just install it.

![Features](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-features.webp)

- **One effect for all mods.** When a mod applies the source effect, the target effect is applied instead. Mods that look for the source effect find the target, so the immunities and cures of both mods work.
- **Mapping files are data pack files.** Ship them with a modpack, change them per world, apply changes with `/reload`.
- **Patterns with `*`.** `*:bleeding*` catches the Bleeding of every mod. `exclude` leaves out the immunities.
- **Fallbacks.** List several effects in `targets`: the first installed one is used.
- **Level.** `amplifierMultiplier` scales the level of the converted effect.
- **Mode.** `mode` sets whether the source mod still sees the effect, or changes only the name and icon.
- **Per-tick actions.** `extraApplyEffectTick` runs another effect's per-tick action as well, for its particles or sounds. `discardEffectTick` turns an effect's per-tick action off.
- **An editor in the game.** `/effectification gui`, for operators (permission level 2), with a search for effects. Changes apply at once.
- **Mistakes are reported in the log** with the file and the mapping: a typo in an Effect ID, an unknown field or mode.
- **Ready-made mappings** for effects that several mods add, see below.

![How to use](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-how-to-use.webp)

Install it and play: the ready-made mappings work without any setup. A Stun from Goety or Alex's Caves is applied as Relics' Stun, and Relics' immunity protects from all of them.

**Ready-made mappings.** Effects:
- Bleeding
- Stun
- Freeze (Frozen, Frosted)
- Chill
- Immolate
- Confusion
- Knowledge
- Sapped
- Lava Vision

Mods whose effect IDs are in the ready-made mappings:
- Majrusz's Progressive Difficulty
- Apothic Attributes (`attributeslib`, `apothic_attributes`)
- Valoria
- Relics
- Alex's Caves
- Alex's Mobs
- Mowzie's Mobs
- More RPG Classes (`more_rpg_classes`, `mrpg_lib`)
- Iron's Spells 'n Spellbooks
- Goety
- Nether Depths Upgrade

The patterns also catch effects with these names from other mods. If none of a mapping's targets is installed, the mapping does nothing.

**To add a mapping:**
- In the game: `/effectification gui` (operators, permission level 2). The editor saves into the world's data pack `datapacks/effectification_gui` and applies the change at once.
- For every world: put a file into `config/effectification/mappings/`, then run `/reload`.
- In a data pack: put a file into `data/<namespace>/effectification/mappings/` (the data pack needs a `pack.mcmeta`), then run `/reload`.

For example, `config/effectification/mappings/stun.json`:

```json
{
  "mappings": [
    {
      "source": "*:stun*",
      "exclude": ["*:stun*_resistance", "*:stun*_immunity"],
      "targets": ["relics:stun", "alexscaves:stunned"]
    }
  ]
}
```

Every Stun except the resistances and immunities becomes Relics' Stun, or Alex's Caves' Stunned when Relics is not installed. The built-in Stun mapping already does this: use the example as a template for your own effects.

![Settings](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-settings.webp)

| Field | If left out | What it does |
| --- | --- | --- |
| `source` / `sources` | - | the source effect: an Effect ID, or a pattern with `*` (`somemod:*` is every effect of one mod; `*:*` is not allowed) |
| `exclude` | none | Effect IDs or patterns that the source skips |
| `target` / `targets` | - | the target effect; with several, the first installed one |
| `amplifierMultiplier` | 1 | multiplies the levels above I, rounded: with `2`, level II becomes III and level III becomes V; level I stays I. The highest level is 256. `0` makes every level I |
| `mode` | `bidirectional` | `bidirectional`: mods that look for the source effect find the target. `unidirectional`: they don't, so the source mod stops reacting to it; removing the source effect (milk, `/effect clear`, other mods) still removes the target. `onlyVisualChange`: the effect stays as it was, and the target's name and icon are shown |
| `extraApplyEffectTick` | none | effects whose per-tick action also runs while the effect of this mapping is active, for their particles or sounds; patterns allowed |
| `discardEffectTick` | none | effects whose per-tick action is turned off. The effect itself stays, and mods still see it. Works on every mob and player while the mapping is loaded, whether or not the effect came through this mapping; patterns allowed |

A per-tick action is what an effect does while it lasts, such as the damage of Poison or the healing of Regeneration.

**Chains.** If A becomes B and B becomes C, A becomes C, and the `amplifierMultiplier` values along the chain are multiplied. A loop (A becomes B, B becomes A) is ignored, with a warning in the log.

**Which mapping wins** when several match an effect:
- A mapping with an exact Effect ID as the source wins over a pattern.
- Between two exact mappings, or between two patterns, the one read later wins.
- A mapping file wins over a static mapping of the same kind.
- A static mapping with an exact Effect ID still wins over a pattern from a mapping file.

**Reading order:**
1. The built-in `data/effectification/effectification/mappings/defaults.json`.
2. `config/effectification/mappings/*.json`, by file name (upper and lower case count as the same).
3. The other data pack files `data/<namespace>/effectification/mappings/*.json`, sorted by the text `namespace/path`.

Each file is read from top to bottom. Only files ending in `.json` in lower case are read. A data pack file with the same namespace and path as another one replaces it, as data packs do. This includes the built-in file: a data pack with its own `data/effectification/effectification/mappings/defaults.json` replaces the ready-made mappings.

**Static mappings** are for an effect of a mod you removed: its Effect ID becomes the target effect, so old worlds and commands keep working. Put them into `config/effectification/static_mappings.json` (same format) on the server and on every client, then restart the game.

**Log level** (`NONE`, `ERRORS`, `WARNINGS` by default, `ALL`): `logLevel` in `config/effectification/effectification.json`.

**Coming from 2.0?** On the first start, the old `config/effectification/effectification.toml` is converted:
- static mappings go to `config/effectification/static_mappings.json`
- your own mappings go to `config/effectification/mappings/converted.json` (the old built-in ones are left out: the ready-made mappings replace them)
- `logLevel` goes to `config/effectification/effectification.json`
- the old file is kept as `effectification.toml.old`
- if something can't be written, the old file stays, the log says why, and the conversion runs again at the next start

Fzzy Config is no longer needed.

**Same idea, for attributes:** [Attributification](https://modrinth.com/mod/attributification).

<!-- promo:start -->
<!-- More from UtherHel: promo cards of other mods go here, two per row, as in the other pages. -->
<!-- promo:end -->

![Support](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-support.webp)

To play on your own server with friends: BisectHosting gives 25% off your first purchase through my link, and I get a small commission.

[![BisectHosting: 25% off your first purchase](https://raw.githubusercontent.com/UtherHel/assets/main/hosting/bisecthosting.gif)](https://url-shortener.curseforge.com/E6jmh)

![License](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-license.webp)

MIT License: free to use, modify, share and include in modpacks, as long as the copyright notice stays with it. See [LICENSE](https://github.com/UtherHel/effectification/blob/main/LICENSE).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

![Divider](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/divider.webp)
