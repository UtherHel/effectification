### Changed
- Update Effectification on the server and on every client at the same time. On Forge and NeoForge, a player with an older version can't join a 2.2.0 server, and a player with 2.2.0 can't join a server with an older version

### Fixed
- Converted effects are the target effect itself, not the source effect with the target's name and icon: they tick, are removed and are saved like the target
- Mapping chains: if A becomes B and B becomes C, A becomes C. A loop (A becomes B, B becomes A) is ignored, with a warning in the log
- Mappings with an exact effect ID as the source and an `exclude` list were ignored without any message. Now they work
- With `unidirectional`, removing the source effect (milk, `/effect clear`, other mods) also removes the converted effect
- `onlyVisualChange` shows the target's icon too, not only its name
- `extraApplyEffectTick` also works with infinite effects
- Forge 1.20.1: `/effect` and other commands accept the source ID of a static mapping, as on Fabric and NeoForge
- Effects saved in worlds from older versions are converted when the world loads: the source effect's stat changes (for example the extra hearts of Health Boost) are removed, the target effect's are applied, and health stays within the new maximum
- Converting a 2.0 config no longer loses mappings, and the old file is kept as `effectification.toml.old`
- Invalid effect IDs in mapping files are reported in the log, with the file and the mapping
- Leaving a single-player world turns its mappings off
- The server checks the data that clients send before using it
- Fabric: an outdated Fabric API is reported at launch instead of crashing the game. Update Fabric API if you see this message

### Editor (`/effectification gui`)
- Saving shows whether it worked, and why it failed
- Asks before closing when there are unsaved changes
- Asks before saving when some mappings have no source or no target
- Saving keeps the fields and mappings that the editor doesn't show
- Marks invalid effect IDs
- A mapping file created in the editor works right away, without `/reload`
