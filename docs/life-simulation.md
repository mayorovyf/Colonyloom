# Colonyloom — life simulation: health, genes, families, character and conversation

[Russian](ru/life-simulation.md) · [Resident outfits from Blockbench](outfits.md) · [Colony blocks and windows](colony-blocks.md)

**Status:** implementation on the `feat/resident-life` branch from `dev` (`5aabd33`). **Revision:** 0.8 · 17 November 2026. Subsystem author: teen_pro_YT.
**The branch's main rule:** the base mod's code (author: Kristalik) is **not modified in a single file**. `git diff --name-status origin/dev` lists only added files (`A`). Life plugs in from the outside: its own `@Mod` entry points, packages, save file, network channel and config. From the base mod it only calls public classes (§2).
**Plan link:** these are packages F1 (population, schedule, happiness) and F5 (medicine) of the [development plan](development-plan.md), started before Gate T closes. To keep technical acceptance intact, the subsystem is switched off by one setting and does not start in test environments (§12).

Owner decisions (8 October 2026): families and children right away; disease danger "as in RimWorld" (serious untreated illness kills, a cold does not); conversations are visible as speech bubbles above heads and in the colony journal. Since 9 November 2026 residents are also **dressed in Blockbench 3D models** ([outfits.md](outfits.md)).

Every new field and constant in our code starts with `teen_pro_YT_`; the network namespace and translations use `teen_pro_yt`. Our code has no comments.

---

## 1. Goal

Citizens should look alive, not like order executors. Each of them has:

- **a body**: diseases with stages, immunity, pain, consciousness, capacities (moving, manipulation, breathing…), death from illness;
- **genes**: diploid traits with dominance, carriers, X-linkage, mutations and inheritance;
- **character**: 2–4 traits that shape needs, mood, pastimes and conversations;
- **needs**: rest, recreation, social, hygiene (food is the existing system);
- **mood**: memories of events, mental breaks and inspirations;
- **relationships**: an opinion of every acquaintance, friends and rivals, couples, engagements, marriages, children, kinship;
- **free time**: the "brain" chooses what to do by schedule, needs and character.

There are **more than 1000 disease varieties**: 184 base diseases (infections, chronic, age-related, genetic, mental, nutritional, injuries and Minecraft-specific) plus deterministically generated strains with their own contagiousness, routes, incubation, severity, immunity and mutations (§4.3).

## 2. How the subsystem plugs into the mod

| Layer | Packages | Contents |
|---|---|---|
| `core` | `colonyloom.core.life`, `colonyloom.core.outfit` | Dependency-free JSON parser, content definitions and validation, catalog and variety generator, life state (`LifeRegistry`), snapshot and neutral save codec, settings. Blockbench model reader (`.bbmodel`, `.geo.json`) and the outfit catalog |
| `gameplay` | `colonyloom.gameplay.life` | Rules: health and infection, mind (needs, mood, breaks), conversation and families, growth and birth, choice of pastimes, tending the sick; the `LifePort` to the world |
| `minecraft` | `colonyloom.minecraft.life`, `colonyloom.minecraft.outfit.client` | Life service, own save file, environment sensors, movement and poses, speech, the child entity `colonyloom:resident_child`, the citizen and colony windows, colony blocks (`colonyloom.minecraft.life.block`), outfit rendering |
| `neoforge` | `colonyloom.neoforge.life` | `LifeMod` and `LifeClientMod` (own `@Mod("colonyloom")`), the `colonyloom-life-server.toml` config, `/colonyloom life …` commands, the `teen_pro_yt` network channel |

Core and rules do not depend on Minecraft and are unit-tested.

**Touch points with the base mod** (reading and calling public API only, no edits):

- FML constructs every `@Mod` class of one `modid`, so our `LifeMod` and `LifeClientMod` run next to `ColonyloomMod`/`ColonyloomClientMod`;
- the server runtime (`MinecraftServerRuntime`) is taken from its `ConstructionExecutorEvent` without installing anything into it; the life service is created lazily on the first server tick after start;
- citizens, colonies, territories and work are read from `ColonyRegistry` and `CitizenRecord` (position, active time, profession, food, whether busy);
- a grown-up child becomes a citizen through the base mod's own `colonyloom citizen create` command, so all its admission checks and limits apply (§10);
- outfits are drawn by a layer added to its `CitizenRenderer` through `EntityRenderersEvent.AddLayers`;
- a right click on a citizen is intercepted by our `PlayerInteractEvent.EntityInteract` listener at HIGH priority and opens the citizen window. The base mod's inventory opens from the "Inventory" button in that window: the server posts the same event again and the base handler checks the rights itself (owner or manager);
- the Town Hall block founds a colony with the base mod's own `colonyloom colony create` command run as the player, and the "Management" button opens its window with `colonyloom ui`. See [colony-blocks.md](colony-blocks.md).
- resident builders raise the colony buildings: the `LifePort.job` port gives a builder a workplace and the `colonyloom:work_site` activity keeps them there in working hours. The base mod's construction engine is not used for this. See [colony-blocks.md](colony-blocks.md).

## 3. Time

- All of a resident's own time (illness, age, pregnancy, needs, memories) runs only on the body's **active ticks**: for an adult citizen this is the base mod's `CitizenRecord.activeTimeTicks` (read only), for a colony child the child entity's own counter. An inactive resident does not age or progress illness; there is no catch-up.
- Updates are batched: a round-robin queue visits residents, processes accumulated active ticks in one step and handles at most `updatesPerTick` residents per tick.
- The time of day (schedule) comes from the dimension's game time.
- One year of life defaults to 24000 active ticks (one game day), pregnancy also to 24000 ticks; both are configurable.

Age stages: baby 0–2, child 3–12, teenager 13–15 (does not work), adult 16–64 (works; romance and children from 18), elder 65+ (works).

## 4. Health

### 4.1. Model

A condition (`Condition`) is an instance of a disease: severity 0..1, immunity 0..1, condition age, incubation, tending quality and due time, infection source. Numbers are stored as integers in millionths (1.0 = 1 000 000) to keep calculation deterministic.

A disease definition sets stages by severity thresholds. Each stage gives capacity offsets, pain, mood, stage contagiousness, work/moving/needs multipliers and visual symptoms (cough, sneezing, chills, vomiting, rash, limp, delirium).

Capacities: consciousness, moving, manipulation, talking, sight, hearing, breathing, blood pumping, blood filtration, eating, metabolism, fertility. Value = (1 + Σ offsets) × Π multipliers, clamped to 0..1.5. Pain lowers consciousness. Vital capacities are breathing, blood pumping and blood filtration: zero means death. Consciousness ≤ 0.1 or pain ≥ 0.8 makes the citizen collapse.

### 4.2. Progression ("as in RimWorld")

On each update:

- severity grows by the disease rate × strain variance × (tended ? tending factor : 1) × genes × age × difficulty;
- immunity grows by the immunity rate × immune strength (genes, traits, age, sleep, food, bed rest, tending quality);
- 100% immunity means recovery and immunity to the family for the time the definition sets (lifelong for measles, short for a cold); cross-immunity to related strains;
- 100% severity of a lethal disease means death; a non-lethal disease is capped at 0.99;
- chronic diseases without immunity: tending suppresses growth, remissions happen;
- self-limiting diseases (a cold) fade after their peak.

Death from illness goes **through the existing death path**: the adapter damages the embodiment with the vanilla `minecraft:generic_kill` damage type through its own `LifeDamageSource` (message "X died of <disease>"). No own damage type is registered, because that would need a datapack, and all content lives in the mod itself. The base mod's normal mechanics follow: cargo drops, the `DEATH` evidence, `markDeath`. A colony child (§10) dies as an ordinary entity. If another mod cancels the death, the citizen stays alive at severity 1.0 and the next update tries again. Without an embodiment and active ticks a disease does not progress.

Difficulty (`life.lethality`): `GENTLE` — nobody dies; `NORMAL` — as in RimWorld; `HARDCORE` — severity ×1.25, immunity ×0.85, contagiousness ×1.5, mutations ×2.

### 4.3. Catalog and varieties

All life content lives **inside the mod** (in its JAR) and is loaded by the mod itself: `colonyloom/life/<kind>/*.json`, with the file list in `colonyloom/life/index.txt`. Datapacks and resource packs are neither needed nor used. Most fields are optional and get defaults by category, so a new disease takes 10–20 lines. A `varieties` block generates strains:

- variety ID: `<base ID>/v<NN>` (for example `colonyloom:influenza/v07`);
- the generator is deterministic: the seed is SHA-256 of (ID, version, number). The same mod version always yields the same catalog;
- each strain has its own contagiousness, severity rate, immunity and incubation multipliers within the given ranges, plus 1–2 mutations: `virulent`, `mild`, `airborne`, `latent`, `resistant`, `fast`, `lingering`, `neurotropic`, `hemorrhagic`, `seasonal`, `zoonotic`, `waterborne`, `stealthy`, `feverish`, `drowsy`, `itchy`;
- the name is built from translation keys: a prefix (place, colour, animal, discoverer) + the base name + the strain code, so RU/EN are translated on the client.

Saved diseases are **pinned** with a full definition snapshot and digest, like recipes and blueprints. A mod update does not change the course of an illness already in progress.

### 4.4. Infection routes

| Route | Event source |
|---|---|
| Conversation and contact | Every interaction of two citizens; intimacy multiplier (chat 1.0, deep talk 1.3, comfort 1.5, courtship 2.5) |
| Airborne | A contagious citizen and neighbours within the disease radius; chance per minute of proximity, spatial index over last positions |
| Food | Every meal (the existing `FOOD`) |
| Water, vectors, animals, climate | A batched surroundings sensor: biome (heat/cold/swamp/jungle), sky, rain, night, water nearby, animals nearby, underground, Nether, End |
| Spontaneous | Chronic, age-related, mental and late-onset genetic diseases: a daily chance by age, genes, traits and mood |
| Injuries | Damage to the embodiment (`LivingDamageEvent.Post`): fall → fracture, fire → burn, cold → frostbite, drowning, explosion, attack → wound infection. At most one roll per citizen per 10 seconds |
| Hereditary | Expressed genome alleles at birth or from the onset age |

Susceptibility: family immunity, organ-system genes, traits (sickly, robust, squeamish), age (children and elders), current illnesses, pregnancy, hygiene. A citizen has at most 12 conditions at a time.

### 4.5. Tending

The doctor profession is `teen_pro_yt:doctor`. Its file lives in our namespace (`data/teen_pro_yt/colonyloom/professions/doctor.json`): the base mod reads professions from every namespace, so its folder stays untouched. A doctor has no base-mod work types and is always free to heal. Doctors are hired at the Infirmary block. **Free adults with the best medicine skill** tend the sick, and a doctor gets priority:

- a colony pass (every 30 seconds) finds patients due for tending and calls the best free healer to each; free means no base-mod work and no urgent need; the healer's leisure or idling is interrupted;
- the healer walks to the patient with the entity's normal navigation and performs `colonyloom:tend_patient` (weight 0: it is never chosen on its own, only assigned by the colony pass);
- a patient may also visit a healer (`colonyloom:see_doctor`); the tending counts if the healer is within 4 blocks;
- quality = base + medicine skill + traits ± randomness. Tending is a logical effect without world mutation and consumes no items; item medicine is the next step;
- **infirmary**: when the patient is within 10 blocks of an Infirmary block, care quality is multiplied by 1.25 and gets +0.05. A patient may walk to the infirmary on their own (`colonyloom:visit_infirmary`) and get basic care there without a healer.

A patient without a healer goes on bed rest (immunity bonus). A contagious citizen with the "caring" trait self-isolates. Illness affects the base mod's work only through standard entity effects: slowness and weakness.

## 5. Genetics

A locus is a `GeneDefinition` (`life/genes/*.json`): alleles with frequencies and dominance, expression mode (`dominant`, `additive`, `recessive_condition`, `dominant_condition`), X-linkage, phenotype effects, the linked genetic disease and its onset age.

- A genome is diploid allele pairs (up to 48 loci); sex is XX/XY.
- New citizens without parents get a genome from population frequencies seeded by their UUID (deterministic, including when old saves are migrated).
- A child takes one allele from each parent; a son's X-linked locus comes from the mother; mutation is 0.5% per locus.
- A carrier of a recessive allele is healthy but can pass the disease on; the sickle-cell trait protects carriers from malaria.
- Genes change immunity, organ resilience, longevity, sleep, chronotype, stress tolerance, pain, fertility, predisposition to allergies, asthma and cancer, and character traits.

## 6. Mind

### 6.1. Needs

Rest, recreation (with "tolerance" for one kind of pastime, so variety matters), social, hygiene. Food is the existing `CitizenRecord.food`. Rates depend on genes, traits, age and illness. Low values produce situational thoughts and slow work.

### 6.2. Mood, memories and breaks

Mood = 40 + character, genes and health + Σ memories + Σ situational thoughts, 0..100. A thought (`life/thoughts/*.json`) has strength, duration, stacking, stack decay and an optional opinion of someone. Break thresholds are 35/20/5 (shifted by traits). A break is chosen by weights: sad wandering, hiding, insulting others, daze, crying, catatonia. A catharsis follows. Above mood 80 an inspiration is possible (work, social, creative).

### 6.3. Character traits

`life/traits/*.json`: effects (the same modifiers as genes and disease stages), pastime and interaction weights, schedule shift, break thresholds, conflicts and spectrum groups (optimist ↔ pessimist, hard worker ↔ lazy, iron will ↔ nervous). Orientation is a separate trait, as in RimWorld.

## 7. Conversation and families

A's opinion of B (−100..100) = compatibility + Σ social memories of B + relationship bonus. Friend ≥ 30, best friend ≥ 70, rival ≤ −30. A citizen keeps up to 24 acquaintances and 16 relationships.

Interactions (`life/interactions/*.json`): chat, deep talk, joke, compliment, kind words, gossip, complaint, news, teaching a skill, advice, argument, insult, jab, comfort, apology, flirt, romantic talk, proposal, breakup, reminiscing, games and stories for children. The choice is weighted by traits, opinion, mood, relationship and age. Results: memories for both, social need, experience, relationship transitions, a speech bubble, a journal entry, infection.

**Families.** Courtship → couple → engagement → wedding (an event for the whole colony). A man and a woman, both adult and fertile, sleeping near each other may conceive: the chance depends on fertility (impotence, infertility, age, illness), mood and the birth-rate multiplier. The child's genome, sex and life UUID are chosen at conception and saved. No place is taken in the base mod's admission at conception: admission belongs to the base mod and stays unchanged. The child lives as our own entity and takes a full citizen's place when it comes of age (§10).

**Pregnancy:** three trimesters with effects (nausea, fatigue, heaviness); birth starts when the term is over and the mother is embodied in a loaded chunk (§10).

**Children:** a baby stays near its parents and the parents feed it (the baby's hunger creates no `FOOD` work in the base mod); a child plays, learns from adults and does not work; traits appear at 3 and 13 from genes and childhood.

## 8. Behaviour: "their own business"

Default schedule: sleep 22:00–06:00, work 06:00–17:00, leisure 17:00–22:00; night owls and early birds shift it, children sleep more.

- **Colony work always wins.** While a citizen has base-mod work (`assignedWorkId`) or a pending meal, life leaves them alone: the current pastime is cancelled and navigation is not taken over. The base mod's scheduler is not changed.
- **Their own work.** In working hours a resident with a job from this subsystem walks to the workplace and stays there until evening. A job is a pair "activity and place" (`Job`): a builder goes to the ordered site, a farmer to the farm, a lumberjack, fisher, herder, craftsman and the rest to their finished building; what they do there is described in [colony-blocks.md, section 7](colony-blocks.md). A sick resident who needs care does not go to work. When the job ends or changes (another site, another building, no work and the worker went on a break), the activity is cut short. A worker who already stands at their task carries on in place after the activity changes and does not walk back to the door.
- **Free time.** Without work the "brain" picks a pastime by utility = base weight × need deficit × traits × mood × time of day × weather × place availability (flowers, water, campfire, bell, lectern, jukebox, bed, a view, trees) × variety × randomness; one of the three best is chosen.
- **Movement** uses the entity's vanilla navigation (`PathNavigation.moveTo`) inside the colony territory; sleep, illness and fainting use the lying pose.
- **56 activities**: work on a building site, in the field, in the woods, fishing, with the herd, in a workshop and on duty, walk, look around, sit, sleep, bed rest, unconscious, chat with a friend, date, visit, comfort, admire flowers, clouds, stars, sunset and sunrise, sit by the water, swim and wash, warm up by the fire, read, music, sing, dance, exercise, meditate, pray at the bell, play (children), play together, stay near parents, care for a baby, see a healer, tend a patient, self-isolate, and breaks (wandering, hiding, crying, stupor, catatonia, insults).

## 9. Visibility

- **Speech bubbles** arrive as the `teen_pro_yt:speech` packet and are drawn above the name. Lines differ for every interaction, disease (coughing, "achoo"), pastime and break; there are ♥ ♪ ☹ symbols.
- **Poses and gestures**: lying down (sleep, illness, fainting), turning to the partner, waving, jumping while dancing, nodding, particles (hearts, notes, anger, sneezes, bubbles, drops).
- **Blockbench 3D outfits**: every citizen and child gets an outfit by kind, sex, age stage and profession; the outfit moves with the body's bones, may hide body layers and replace the skin ([outfits.md](outfits.md)); it arrives as the `teen_pro_yt:outfit` packet.
- **Name** on the entity; a child's height uses the vanilla `minecraft:scale` attribute (0.4 to 0.96 by age).
- **Colony journal**: a ring buffer of 256 events per colony (saved).
- **Citizen window**: right-click a citizen or a child. The resident is shown on the left; the tabs "Main", "Needs", "Health", "Character", "Family" and "Journal" with bars are on the right. Data comes from the server (`teen_pro_yt:card`) for colony members and operators (level 2).
- **Colony window**: right-click the Town Hall block to open a book with the bookmarks "Overview", "Residents", "Buildings", "Health", "Relations" and "Journal". A resident's name opens the citizen window; the Overview appoints the mayor and orders the hall's own structure. The book arrives in the `teen_pro_yt:building` packet. The mod has no key bindings. See [colony-blocks.md](colony-blocks.md).

## 10. Children and coming of age

A child is **our own entity** `colonyloom:resident_child`, not a base-mod citizen. Birth therefore touches neither the base mod's admission, nor its save, nor its work.

1. Birth starts when the term is over and the mother is alive, embodied and standing in her colony's territory in a loaded chunk.
2. The child entity appears next to the mother with a UUID equal to its life UUID; the child's life record is created with it and the pregnancy is closed.
3. The child stays near its parents, walks inside the territory, plays, grows (scale by age), falls ill and talks; it has no base-mod work. Right-clicking a child shows its card.
4. At 16 the child **becomes a full citizen**: the service runs the base mod's `colonyloom citizen create <colony> <x> <y> <z>` command as the server, reads the new citizen's UUID from its reply and binds the same life to it (name, genes, character, memories, relationships). The child entity is removed and the journal records the coming of age. If the base mod refuses (no capacity, colony unavailable, persistence unavailable), it retries every 1200 ticks.
5. A child entity without a life record (for example after the life file was deleted) gets a new life if its colony exists, otherwise it is removed; a second copy of the same life is removed too.

## 11. Saving

- Own file: `<world>/data/colonyloom_teen_pro_yt_life.dat` (compressed NBT, schema `1`, 64 MB limit). The base mod's save is **not changed**: no schema bump, no new records, no migrations.
- Atomic write: a temporary file and `ATOMIC_MOVE`, falling back to a plain replace. A corrupt file is set aside as `.corrupt-<time>` and lives start over; the world still loads.
- Written together with the world save (the overworld save event), so `/save-off` is respected.
- The record codec lives in core and works on a neutral tree (Map/List/strings/numbers); the NBT adapter only converts tree ↔ NBT, so the codec is fully unit-tested.
- Saved diseases are **pinned** with a full definition snapshot and a digest; updating the mod does not change a running illness.
- An adult's life is bound to the UUID of their base-mod record. When the base mod marks the citizen dead, the life is marked dead as well; the dead who are not referenced by living relatives are pruned (`prune`, up to 8 per colony pass).
- Rollback: the base mod's save does not depend on life. A build without this branch opens the world as before: the life file is simply not read and the game skips colony child entities as unknown when loading chunks.

## 12. Load, limits and the switch

- Server config — **`colonyloom-life-server.toml`** (the world's `serverconfig` folder), section `[life]`: `enabled` (`true`), `lethality` (`gentle`/`normal`/`hardcore`), `ticksPerYear` (24000), `pregnancyTicks` (24000), `contagion` (0..5), `birthRate` (0..5), `names` (`ru`/`en`), `speech`, `updatesPerTick` (16, 1..256), `scansPerTick` (2, 1..64: environment sensor and place search), `socialChecksPerTick` (32, 1..512). Section `[colony]`: `townHallRadius` (32, 8..64 — half the side of a new colony's territory) and `starterCitizens` (4, 0..16). Changes are picked up once a second; invalid values are rejected with a log line and the previous ones stay.
- State is bounded by construction: conditions ≤ 12, immunities ≤ 24, memories ≤ 32, acquaintances ≤ 24, relationships ≤ 16, loci ≤ 48, traits ≤ 4, journal ≤ 256 per colony, pinned diseases ≤ 256, lives ≤ 4096.
- The subsystem **does not start** on `GameTestServer` or with any `colonyloom.test*` system property, so native tests and T acceptance rigs behave exactly as before. Colony blocks and the citizen window stay: without life a right click on a citizen opens its inventory as before. Force it with `-Dcolonyloom.life.force=true`.
- **Failure isolation:** a failed service start or three failed ticks in a row switch life off until the world is reopened (state is saved first); colonies keep working without it.

## 13. Commands

All commands are the `life` branch inside `/colonyloom`. It is registered after the base mod's commands (low priority) and merges into its root without changing its permissions or subcommands.

- `/colonyloom life info [resident]` — everything about a resident; `resident` is a life UUID, a base-mod citizen UUID or an entity UUID; without it, the citizen or child the player looks at (up to 8 blocks). Requires colony membership or operator rights.
- `/colonyloom life journal [colony] [count]` — latest events; without a UUID, the colony whose territory the player stands in.
- `/colonyloom life diseases [page]` — the disease catalog.
- Operator (level 2): `life infect <resident> <disease>`, `life cure <resident> [disease|family]`, `life epidemic <colony> <disease> [count]`, `life age <resident> <years>`. Disease IDs are tab-completed.

## 14. Network

Channel `teen_pro_yt`, version `1`, required (server and client run the same JAR). Packets: `outfit` (entity → outfit), `speech` (entity → line), `view_request` (client → server: colony, tab, page; at most once per 4 ticks) and `view` (a screen page, up to 50 rows), `card_request` and `card` (the citizen window: up to 8 tabs of 40 rows), `action` (client → server: open a citizen's inventory or the management window; at most once per 4 ticks), `building` and `building_action` (the book window of a building or the town hall: up to 8 bookmarks, 64 rows and 32 buttons; a press at most once per 4 ticks). Every field is length-bounded and validated on read.

## 15. Verification

- `core`/`gameplay`/`minecraft` unit tests: parser, content validation, catalog ≥ 1000 and determinism, disease progression and the immunity race, death, infection, inheritance and carriers, needs, mood, breaks, conversation, couples and birth, pastime choice, tending the sick, save codec round trips, Blockbench model reading (equal to vanilla geometry and UVs), the outfit catalog and every model shipped in the mod. **406 tests, 0 failures** (on `dev` `5aabd33`, including the owners' tests).
- New `minecraft` and `neoforge` code was compiled whole against Minecraft 1.21.1 and NeoForge 21.1 API stubs checked against NeoForge and FML sources, with the base mod's files reduced to signatures: 0 errors.
- `git diff --name-status origin/dev` — only `A`, no `M`/`D`.
- There is no full Gradle build with Minecraft/NeoForge where the code was written (the Minecraft/NeoForge Maven is unreachable). **Required locally:** `./gradlew check assemble` and a manual client run following the checklist in `ПРОЧТИ.txt` (town hall, citizen window, children, outfits, commands, saving and rejoining).
