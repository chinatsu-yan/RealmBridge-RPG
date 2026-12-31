# Changelog — RealmBridge RPG

All notable changes to **RealmBridge RPG (`realmbridge`)** are documented in this file.

---

## [1.0.0] — V1.0.0 Release (Minecraft 26.1.2 / NeoForge 26.1.2.130)

First full production release of **RealmBridge RPG**, unifying Western Sword & Sorcery and Eastern Xuanhuan action RPG systems with 100% native Minecraft `26.1.2` rendering, full singleplayer Esc-pause parity, and dedicated multiplayer server support.

### Wave 5 — V1.0.0 Final Release Polish, Audio, Atmosphere & E2E Verification
- **Procedural ARPG OGG Vorbis Soundscapes (`sounds.json` + custom `.ogg` assets)**: Replaced vanilla placeholder sounds with synthesized, peak-normalized 44.1 kHz OGG Vorbis sound effects covering all 10 combat, skill, and boss events (with pitch/timbre variations for high-frequency attacks and dodges).
- **Cataclysm Pixel-Art Mod Banner Logo (`logo.png`)**: Added crisp `512x256` RGBA pixel-art banner (`logoBlur=false`, `FilterMode.NEAREST`) wired cleanly into `META-INF/neoforge.mods.toml` for the NeoForge Mod List screen.
- **Regional & Dungeon Ambient Atmosphere Particles (`AmbientAtmosphereController`)**: Added Esc-pause-safe client ambient particle effects tailored per region and dungeon (Starwave hub stardust, Twilight spores, Qinglan bamboo petals, Rift embers, Ashen Sanctum drifting ash, and Taixu cloud-sea mist).
- **Fair Telegraphed Dungeon Hazards & Spotless Slot Recycling**: Upgraded Taixu Sword Steps line hazard to use a fair 30-tick World-Tick delayed telegraph resolution window, switched arena clear traversal to top-down Y with `Block.UPDATE_SUPPRESS_DROPS`, and discarded stray `ItemEntity` drops on slot recycle.
- **End-to-End Progression & Balance Verification Suite (`V1EndToEndProgressionTest`)**: Added automated JUnit 5 verification covering Lv.1→Lv.30 Western & Eastern solo progression, all 3 Boss solo TTK/stagger sanity windows, and full V1 datapack referential integrity.
- **Release Packaging & Documentation**: Bumped mod version to `1.0.0` (`realmbridge-1.0.0.jar`), finalized `neoforge.mods.toml` metadata, and published bilingual `README.md` and `CHANGELOG.md`.

### Wave 4 — Grand World Hub, Atmospheric Dungeons, 9 Custom NPCs, Boss 2/3 Combat & Action VFX
- **Starwave Nexus Hub & Wild Outposts (`SampleWorldGenerator`)**: Rebuilt the auto-generated hub with a central astrolabe fountain & amethyst spire, Western Paladin altar & Gothic forge hall, Eastern double-eave Qinglan pavilion & spirit spring alchemy hall, dual-realm bounty gazebo, twin 11-block dungeon portals, 3 styled wild outposts, and Mingyan's split magma/jade rift altar.
- **Gothic & Xianxia Dungeon Architecture (`DungeonArenaBuilder`)**: Overhauled `ashen_sanctum` with soaring pointed ribbed vaults (up to `y=85` for Boss Alkas's wings), hanging `IRON_CHAIN` soul-lantern chandeliers, ruined dark-oak pews, magma floor fissures, Gothic portcullis gatehouses, a 17-block backlit stained-glass Rose Window, and a raised altar; overhauled `taixu_sword_tomb` with multi-layer drifting cloud-sea strata, 3 upturned Eastern Torii sword archways, a curved Yin-Yang Bagua mosaic terrace with open-air pedestal for `TaixuSteleEntity`, and 6 colossal 14–16 block tilted ancient swords encircling Boss Xuanxiao's summit.
- **9 Custom Cataclysm Dual-Layer NPC Skins**: Crafted `64x64` RGBA dual-layer pixel-art skins (7 classic-arm + 2 slim-arm) for all 9 V1 NPCs with clean UV isolation and 3D render previews.
- **Boss 2/3 Real-Time Animations, Guided Flying Swords & Taixu Stele**: Wired `BossFightController` single-source authority across all 3 bosses (eliminating duplicate boss bars), mapped all Mingyan & Xuanxiao named skills to animation clips, implemented real guided `FlyingSwordProjEntity` volleys for Xuanxiao, spawned interactive `TaixuSteleEntity` on the Room 2 terrace, and upgraded combat/dungeon notifications to localized color-coded messages.
- **Action Combat VFX & Authoritative Stagger Routing**: Fixed slash-arc origin broadcasting on empty swings and hits, added alternating 3-hit slash trajectories with double-sided ribbons, restrained distance-attenuated camera micro-shake (Esc-pause safe), critical impact sparks, and unified authoritative Boss stagger damage routing.

### Wave 3 — Cataclysm / Mowzie's Mobs Full-Roster Visual Overhaul
- **Bosses, Mobs, Weapons & VFX Pixel-Art Upgrade**: Upgraded Boss 1 (`Alkas`), Boss 2 (`Mingyan`), Boss 3 (`Xuanxiao`), all 4 mob archetype skeletons, 51 custom 3D weapons/offhands (with `+5/+10/+15` enhancement aura states), and emissive render layers to cohesive Cataclysm-grade hand-painted pixel art with crisp discrete shading and zero external render dependencies.

### Wave 2 — Complete V1 Gameplay Systems (M1–M4) & Boss 2/3 Integration
- **M1 Client HUD, Input & Telegraph Engine**: Delivered zero-conflict ARPG keybinds (`Z/X/C/V/R`, `G`, `Left Alt`, `K/I/J/O`), floating damage numbers, custom HUD bars/cooldown wheels, 11 custom particles, and world-space ground telegraph renderers.
- **M2 Classes, Skills, Equipment & Forge**: Implemented 6 base classes, 12 branches, 24 specializations, 76 data-driven skills, 110 item templates, 24 affixes, 56 gems, 6 sets (including 3+1 Rift Mix bonuses), 10-slot equipment panel, and full enhance/reforge/socket/inherit forge pipeline.
- **M3 Mobs, Bosses, Party & Instanced Dungeons**: Implemented 24 mob entities, 8 elite affixes, Boss 2 (`Mingyan` with 4 `PartEntity` weakpoint sockets) & Boss 3 (`Xuanxiao` with stele/bagua props), 1–4 player party scaling, solo-friendly revives, and frame-sliced `realmbridge:dungeon_pool` slot allocator.
- **M4 World, NPCs & Quests**: Implemented 5 regions, waystone fast travel, 9 interactive NPCs with dialogue trees, 37 quests (mainline, side, and daily bounties), and zero-setup sample world bootstrapping.

### Wave 1 — M0 Engine Architecture, M1 World-Tick Kernel & Boss 1
- **NeoForge `26.1.2.130` / Java 25 Foundation**: Established ModDevGradle `2.0.152` build, `RpgMod` registries, typed `CustomPacketPayload` networking, `PlayerRpgProfile` `Codec` + `AttachmentType` (`copyOnDeath`) persistence, `RpgDataManager` reload pipeline, and `/rpg` admin/debug commands.
- **M1 Combat & 4-Stage Stat Kernel**: Implemented 4-stage stat aggregation, defense mitigation curves, World-Tick 3-hit combo state machine, stamina/dodge I-frames + Perfect Dodge, rechargeable healing flasks, and Solo Stance detection with full JUnit 5 test coverage.
- **Boss 1 Integration**: Compiled and landed `BossAlkasEntity` and `HolyFlamePillarEntity` with native `RpgEmissiveLayer` and 10 hot-reloadable NeoForge animation JSONs.

### Verified V1.0.0 Quality Baseline
- **Platform**: Minecraft `26.1.2` + NeoForge `26.1.2.130` + Java `25` (`100%` native rendering).
- **Content Scale**: `430` validated datapack JSONs, `1300 / 1300` bilingual `zh_cn` & `en_us` translation keys, `6` base classes / `12` branches / `24` specializations, `76` skills, `51` custom 3D weapons, `24` mobs, `3` multi-phase bosses, `2` instanced dungeons, `9` custom NPCs, `37` quests, `10` custom procedural OGG sound events.
