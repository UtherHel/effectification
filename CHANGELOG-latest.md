### Added
- Mappings are data-pack files now: `data/<namespace>/effectification/mappings/*.json`, applied with `/reload`. Files in `config/effectification/mappings/` work the same for every world
- An editor in the game for operators: `/effectification gui` lists every mapping file, edits each mapping and searches all effects; your files go into a data pack of the world
- The server sends its mappings to every player, so names, icons and levels of converted effects match on the client
- Minecraft 26.1, 26.2 and 26.3 support (Fabric and NeoForge)
- Minecraft 1.20.4, 1.20.5 - 1.20.6, 1.21.2 - 1.21.3, 1.21.4, 1.21.5, 1.21.9 - 1.21.10 and 1.21.11 support (Fabric and NeoForge); 1.21.6 - 1.21.8 on Fabric, 1.21.7 - 1.21.8 on NeoForge
- All supported versions: Fabric 1.20.1 and 1.20.4 - 26.3, Forge 1.20.1, NeoForge 1.20.4 - 1.20.6, 1.21.1 - 1.21.5 and 1.21.7 - 26.3

### Changed
- Fzzy Config is no longer needed. The settings of 2.0 (`config/effectification/effectification.toml`) are moved on the first start: static mappings to `config/effectification/static_mappings.json`, your own mappings to `config/effectification/mappings/converted.json`, the log level to `config/effectification/effectification.json`
- The built-in mappings work on every loader, Fabric included, and know the new IDs of Apothic Attributes (`apothic_attributes`) and More RPG Classes (`mrpg_lib`) on 1.21; Goety's Stunned joins the Stun mapping, Goety's Chill Hide is no longer taken for Chill
- Mistakes in mapping files are logged with the file and the mapping: a typo in an effect ID, an unknown field (with a suggestion) or mode; one line counts the active mappings and those waiting for a mod that is not installed
- The default log level is WARNINGS; messages from effects applied every tick are logged once instead of every time
- `somemod:*` is allowed as a source or discard pattern (every effect of one mod); only `*:*` is refused
- One codebase for all Minecraft versions and loaders (Stonecutter); Architectury API is no longer required

### Fixed
- A static mapping whose source is a registered effect now converts it; before, the effect stayed the source while checks for it looked for the target
- The amplifier of a converted effect follows upgrades: an effect raised to a higher level kept the old converted level
- `extraApplyEffectTick` works when the target differs from the source, and runs on the server only, as effect ticks do
- The name and level of a converted effect are right even before anything else asked for the effect (tooltips, the HUD)
- Rare crashes or wrong results in single player from caches shared by the server and the client thread
- Static mappings work on Forge 1.20.1: saved effects of a removed mod load as the target (commands there still need the target's own ID)
