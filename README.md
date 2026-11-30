![Effectification](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/banner.webp)

<p align="center">
<a href="https://www.curseforge.com/minecraft/mc-mods/effectification"><img src="https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/button-curseforge.webp" alt="CurseForge" height="40"></a>
<a href="https://modrinth.com/mod/effectification"><img src="https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/button-modrinth.webp" alt="Modrinth" height="40"></a>
<a href="https://github.com/UtherHel/effectification"><img src="https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/button-github.webp" alt="GitHub" height="40"></a>
</p>

**Bleeding is bleeding.** Three mods add Bleeding, two add Stun, and each checks only its own: an immunity from one does nothing against another, and two of them stack on the same target. Effectification turns an effect of one mod into the matching effect of another, so every mod sees one and the same effect.

Minecraft 1.20.1 - 26.3: Fabric 1.20.1 and 1.20.4 - 26.3, Forge 1.20.1, NeoForge 1.20.4 - 1.20.6, 1.21.1 - 1.21.5 and 1.21.7 - 26.3. Install it on the server and on every client. Fabric needs Fabric API.

![Features](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-features.webp)

- **One effect for all mods.** The target effect is applied wherever the source would be, and checks for the source find it, so immunities and cures of both mods work.
- **Mappings are data-pack files,** so you can ship them with a modpack, change them per world and apply them with `/reload`.
- **Wildcards:** `*:bleeding*` catches the Bleeding of every mod, `exclude` leaves the immunities alone.
- **Fallbacks:** list several targets, and the first one that is installed is used.
- **Fine control:** scale the level, change only the name and icon, stop the source mod from reacting, keep another effect ticking for its particles, or block an effect's tick.
- **An editor in the game** for operators: `/effectification gui`.
- **Mistakes are reported in the log** with the file and the mapping: a typo in an effect ID, an unknown field or mode.
- **Ready-made mappings** for Bleeding, Stun, Freeze, Chill, Immolate, Confusion, Knowledge, Sapped and Lava Vision of Majrusz's Progressive Difficulty, Apothic Attributes, Valoria, Relics, Alex's Caves, Alex's Mobs, Mowzie's Mobs, More RPG Classes, Iron's Spells, Goety, Eidolon, Ars Nouveau and Nether Depths Upgrade. A mapping for a mod you don't have does nothing.

![How to use](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-how-to-use.webp)

Install it and play: a Stun from Goety, Alex's Caves or Valoria is applied as Relics' Stun, and Relics' immunity protects from all of them.

To add a mapping, use `/effectification gui` (your files go into a data pack of the world) or put a file into any data pack, for example `data/mypack/effectification/mappings/stun.json`:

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

Every Stun except the resistances and immunities becomes Relics' Stun, or Alex's Caves' Stunned when Relics is not installed. Files in `config/effectification/mappings/` work the same, for every world.

![Settings](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-settings.webp)

| Field | If left out | What it does |
| --- | --- | --- |
| `source` / `sources` | - | the effect to replace: an ID, or a pattern with `*` (`somemod:*` is every effect of one mod; `*:*` is not allowed) |
| `exclude` | none | IDs or patterns the source skips |
| `target` / `targets` | - | the effect to use instead; with several, the first installed one |
| `amplifierMultiplier` | 1 | the level is multiplied by it (kept within 0 - 255) |
| `mode` | `bidirectional` | `bidirectional`: checks for the source find the target; `unidirectional`: they don't, so the source mod stops reacting; `onlyVisualChange`: only the target's name and icon are shown |
| `extraApplyEffectTick` | none | effects whose tick also runs while the target is active, for their particles or sounds |
| `discardEffectTick` | none | effects whose tick is blocked; patterns allowed |

When two mappings name the same effect, the later one wins: first the built-in file `data/effectification/effectification/mappings/defaults.json`, then `config/effectification/mappings/`, then the data packs. A data pack with a file of the same path replaces the built-in one.

**Static mappings** are for an effect of a mod you removed: its ID becomes the target, so old worlds and commands keep working. They go into `config/effectification/static_mappings.json` (same format) on the server and every client, and need a restart. On Forge 1.20.1 commands still need the target's own ID.

**Log level** (`NONE`, `ERRORS`, `WARNINGS` by default, `ALL`): `logLevel` in `config/effectification/effectification.json`.

**Coming from 2.0?** The mappings of the old `effectification.toml` are moved to `config/effectification/` on the first start. Fzzy Config is no longer needed.

**Same idea, for attributes:** [Attributification](https://modrinth.com/mod/attributification).

<!-- promo:start -->
<!-- More from UtherHel: promo cards of other mods go here, two per row, as in the other pages. -->
<!-- promo:end -->

![Support](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-support.webp)

Want your own server to play on with friends? BisectHosting runs Minecraft servers, and renting one through my link supports my mods: I get a small commission.

[![BisectHosting: recommended by UtherHel](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/bisecthosting-banner.webp)](https://url-shortener.curseforge.com/E6jmh)

![License](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/title-license.webp)

MIT License: free to use, modify, share and include in modpacks, as long as the copyright notice stays with it. See [LICENSE](https://github.com/UtherHel/effectification/blob/main/LICENSE).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

![Divider](https://raw.githubusercontent.com/UtherHel/effectification/main/docs/desc/divider.webp)
