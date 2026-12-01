### Changed
- Effectification 2.2.0 must be installed on both the client and the server: on Forge and NeoForge a player with an older version can't join a server with 2.2.0, and the other way round

### Fixed
- Converted effects now really are the target effect: they tick, stack, get removed and are saved like the target, instead of only looking like it
- Chains of mappings work: A → B and B → C turn A into C; a loop of mappings is ignored with a warning in the log
- A mapping with an exact source ID and `exclude` now works (it was silently ignored)
- `unidirectional`: removing the source effect (milk, `/effect clear`, other mods) removes the converted effect too
- `onlyVisualChange` shows the target's icon as well as its name
- `extraApplyEffectTick` works for infinite effects too
- Forge 1.20.1: `/effect` and other commands accept the source ID of a static mapping, as on the other loaders
- Worlds from older versions: converted effects get the target's attribute modifiers, and the source's are removed (for example the extra health of Health Boost)
- Converting the 2.0 config no longer loses mappings, and the old file is kept
- Invalid effect IDs in mapping files are reported in the log with the file and the mapping
- After leaving a single-player world, its mappings no longer stay active on the client
- Servers check packets from clients before using them
- Fabric: an outdated Fabric API is reported at launch instead of causing a crash

### Editor
- Shows whether a save worked; a failed save is no longer silent
- Asks before closing with unsaved changes
- No longer drops fields and mappings it doesn't show
- Marks invalid effect IDs
- A new file takes effect at once, without `/reload`
