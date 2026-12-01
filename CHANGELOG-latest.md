### Changed
- The network protocol changed (channel v3): the client and the server both need Effectification 2.2.0; a player with an older version cannot join a server with 2.2.0 and the other way round

### Fixed
- Static mappings on Forge 1.20.1: `/effect` and other commands accept the source ID of a static mapping, as on the other loaders
- An effect is really converted when it is applied: the entity gets the target effect instead of the source with a different look
- Chains of mappings are followed (A to B and B to C turn A into C); a loop of mappings is ignored with a warning
- `exclude` is checked against the effect actually applied, not only against the pattern
- `unidirectional` mappings: removing the source effect (`removeEffect`, milk, commands) removes the converted effect too, while `hasEffect` and `getEffect` of the source still do not find it
- `onlyVisualChange` shows the target's icon as well as its name
- `extraApplyEffectTick` runs for infinite effects too
- Effects saved in worlds from older versions are converted with their attribute modifiers: the source's modifiers (for example the extra health of Health Boost) are taken off and the target's are put on at its level
- Network packets from clients are checked (size, permissions, values) before the server uses them
- The editor shows the server's answer when a file is saved, so a failed save is no longer silent
- The editor no longer loses fields or mappings it does not show when a file is saved
- Converting the 2.0 config keeps every mapping and setting, and keeps the old file
- Effect IDs in mapping files are checked for valid syntax, with the file and the mapping in the message; the editor marks the same IDs as invalid (no `#tag`, no ID without a namespace)
- A new file saved from the editor takes effect at once, also when its namespace already exists in another data pack

### Build
- JUnit tests for mapping parsing, matching and conversion
- Publishing runs as a dry run unless `publish.dry_run = false` is set; access tokens stay out of the configuration cache; the GitHub release is created only when `publish.github` is on
- Fabric API now has a lower bound (the version it is built against); Fabric Loader 0.15 is enough on 1.20.1
- Mod metadata links to the sources and the issue tracker
