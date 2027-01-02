# Colonyloom — verification and acceptance

[Russian](ru/verification.md)

## Alpha 9

Use a **disposable copy** of a generated seed 1 village near X 240 Z 176. Stage the save under `colonyloom-neoforge/build/observe/<tag>/saves/walk` and create an empty `disposable` marker in the tag directory. Run `:colonyloom-neoforge:runClient -PobserveVillage=<tag>` with a fresh copy for each run. Add `-PnightTest=true` for sleep or `-PoutfitTest=true` for menu clicks. The client changes the test world and stops automatically. Verify distinct BED_OK positions, realSleep > 0, invalidSleep = 0 and GEAR_TEST PASS. Check the screenshots. Run the server route scenario with `-PvillageSeed=1 -PvillageExplore=routes` and a local accepted EULA.

## Construction in Alpha 8

Use seed 1 and a new disposable server world for each `-PvillageExplore` mode. Check the explicit `VILLAGE_RESULT` line in addition to the Gradle result. The modes are `ledger` for repeated damage, `partial` for a missing supply, `packed` for full inventories, `house` for exact-cost placement, `upgrade` for masonry and iron delivery, `crew` for two workers and sleep, and `supply` for a lumberjack handoff.

## Prerequisites

JDK 21 x64; the Gradle wrapper from the checkout; Minecraft 1.21.1 + NeoForge from `gradle.properties`. Dedicated fixtures require a file containing `eula=true`, already accepted by the owner; the runner does not accept the terms automatically. All crash/load scenarios create new disposable worlds under `colonyloom-neoforge/build/reports/colonyloom/`. Do not use a working world.

Windows: `cmd /c gradlew.bat`; POSIX: `./gradlew`. The commands below are Windows commands run from the repository root. Desktop/OpenGL is required for management/scale UI; the absence of a graphical client is not replaced by a model test.

## Quick gate

```text
cmd /c gradlew.bat check assemble --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:verificationManifest --no-daemon --console=plain
```

`check` verifies architectural boundaries and core/model suites and compiles **all** native GameTest classes/resources. It does not launch Minecraft. `verificationManifest` records source/build-config/content hashes, JDK/OS/CPU-count/RAM details, and the fixed `gradle/acceptance-profile.json`; NOT_RUN status is not acceptance.

## Offcraft development client

Install [Offcraft](https://github.com/mayorovyf/Offcraft/blob/main/spec.md) for local client automation, not on a dedicated server. Windows x64, a desktop/OpenGL session, Java 21 and Node.js 22+ are required. This project pins NeoForge 21.1.269. Offcraft requires at least 21.1.259. Previous 21.1.252 runtime/load evidence is historical, not acceptance for this loader update.

```text
node scripts/install-offcraft.mjs C:/Projects/MinecraftMods/Offcraft
cmd /c gradlew.bat :colonyloom-neoforge:prepareOffcraft --no-daemon --console=plain
node scripts/offcraft-mcp.mjs --write-config
```

The installer takes an existing Offcraft Git checkout with built `dist/` artifacts. It verifies fixed SHA-256 values for the NeoForge 1.0.0 JAR, three MCP modules and MIT notice from revision `aa1f6403e5eacfbc5f7c5638b07999edf3b0a7fe`. Each invocation archives that revision into a fresh ignored `.offcraft/source-<unique>/`, applies `scripts/offcraft-loading.patch` once and rebuilds with **Offcraft's Gradle 9.5.0 wrapper**, not Colonyloom's wrapper. Its temporary source/build directory is removed in `finally`; existing source trees and the upstream checkout remain untouched. Git, tar, Java and network/cache access for Gradle dependencies are required. The patch replaces string class-name checks with remappable type checks: otherwise `new/load` incorrectly returns `load_requires_attention` for NeoForge's `ReceivingLevelScreen`. The locally patched 1.0.0 JAR is copied to `colonyloom-neoforge/runs/offcraft/mods/`; MCP files/license are copied to `.offcraft/`, with installed hashes and patch SHA-256 in `.offcraft/install.json`. No production dependency or fixture mod is added. Repeat installation only with this instance stopped; concurrent installation is not supported.

`prepareOffcraft` compiles Colonyloom and generates the real ModDevGradle launch without starting Minecraft. Before changing config or exporting the launch, it requires the installation receipt, expected version/revision/patch, current patch SHA-256 and an exact match between the installed JAR bytes and their recorded SHA-256. Missing/stale receipts or replaced JARs refuse preparation; rerun the installer rather than editing the receipt. This is local installation integrity, not authentication against an attacker able to rewrite both JAR and receipt. It preserves other `config/fml.toml` settings while setting `earlyWindowControl=false`, then writes private `launch.offcraft.json` (`java`, `args`, `gameDir`, `env`). Regenerate after code/build changes or removal of generated launch files. Do not use Fabric arguments or invoke the mod with `java -jar`.

Merge only the `offcraft` entry from ignored `mcp.offcraft.local.json` into the MCP host's existing configuration. The entry invokes `scripts/offcraft-mcp.mjs` by absolute path; it reads the local launch, applies the generated environment and reuses upstream `launchAdapter`. The host owns the client process; do not start `runOffcraft` alongside it. MCP stdout is JSON-RPC only; continuously drain stderr. No global assistant settings are changed by this installation.

For direct JSONL, read the same launch file and spawn its Java executable/argument array with `cwd=gameDir`, merged `env`, shell disabled and three piped streams; reuse `.offcraft/mcp/adapter.mjs` `GameBridge`. Never pipe through Gradle or a batch wrapper. Wait for `ready`, inspect onboarding/status, then await terminal responses for mutating commands. Use one session per instance and unique absolute capture paths under `.offcraft/`; all worlds/logs/configs remain ignored. `quit` or stdin EOF saves and shuts down normally; drain through process close. Neither route authenticates a Microsoft account.

Acceptance uses a uniquely named disposable world: hidden status, actual Colonyloom UI capture, observe/inventory, movement/capture/released input, exact-action cancellation, MCP handshake/error/cancelled-call behavior, normal quit, EOF and saved-world reload. Builds alone do not satisfy these checks. Offcraft does not close Gate T or the 300-resident economy barrier.

## Physical regressions and recovery

```text
cmd /c gradlew.bat :colonyloom-neoforge:runGameTestServer -PcolonyloomGameTestDirectory=build/reports/colonyloom/native-current --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:dedicatedSmoke --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:firstMutationSmoke --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:storageSmoke -PcolonyloomStorageCalibration=true --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:deliverySmoke :colonyloom-neoforge:productionSmoke :colonyloom-neoforge:needsSmoke --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:recoverySmoke --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:managementSmoke --no-daemon --console=plain
```

By default, the owner-accepted EULA is read from `colonyloom-neoforge/runs/server/eula.txt`. To use another already accepted file: `-PcolonyloomEulaFile=<path relative to colonyloom-neoforge or absolute>`. Do not copy an EULA from someone else's environment to bypass consent.

A required GameTest FAIL, a crash without the expected witness, unfinished work, or missing observations is FAIL. Read the runner's final result and individual facts; exit=0 alone does not prove a physical outcome.

Navigation consumer regressions distinguish ready WAITING discovery from native MOVING polling. Pending-query cancellation, reentrant search/apply replacement, pre-entry position supersession and post-apply readiness loss must preserve exact request identity and release old movement/query/route capacity without releasing a successor's demand. Backend exceptions remain failures; cleanup exceptions are suppressed, never converted into a successful typed outcome.

Chunk eviction plans share paid visits with pending admission discovery. A normal request blocked by unrelated critical capacity must not bury a feasible critical domain behind an entire eviction scan; normal blockade refusal, atomic all-ring admission and shared native ticket accounting remain enforced.

Pending discovery also rotates per-lane FIFOs: a feasible critical domain must not wait behind every normal desire during a critical blockade. The existing overall dirty-rescan quota still applies, and normal requests must resume after capacity release.

Production work admission denial must retain the accepted production order and its allocated kit without creating partial work. A later budgeted visit after capacity release must bind one work and complete the original batch; a native tick must not crash on this typed refusal. This regression does not by itself prove economy drain.

Unpaced native GameTest setup prepares only the already-ticketed radius-two FULL halo with `getChunk(..., FULL, false)` before waiting for real block/entity ticking. This creates no extra UNKNOWN tickets and does not substitute loaded chunks for readiness. The original 63-route and cargo-safe food-return fixtures retain their total deadlines and physical assertions; failure diagnostics report native loaded/block/entity states before cleanup.

Physical continuation regressions require exact captured work identity/revision, bidirectional original citizen assignment and binding epoch across synchronous callbacks. An executor-owned typed assigned WAITING transition retains navigation only; fresh RUNNING capture is required before transfer, craft, placement or food expense. A stale pre-effect continuation leaves native property unchanged; a stale post-effect continuation preserves exact/conservative AMBIGUOUS evidence and blocks recovery without compensation or replay. Construction MATERIALS/protection/conflict backoff keeps its existing deadline while waiting, rather than extending it on each scheduler turn.

Cargo-safe food preemption owns its non-delivery work's wait revision and navigation. Scheduler suppression of ordinary construction/production must not rewrite that wait to MATERIALS. Native builder-return scenarios run through the actual scheduler, preserving original cargo and allocation identity across walking, full/removed/vetoed receivers, and safe assignment release.
Cargo-bearing preemption that begins in ASSIGNED must first enter an assigned food-unload WAITING state; existing consumer-owned waits retain their revision. The native nearby-return fixture begins ASSIGNED and must unload the same four items before releasing the worker for food.

Construction pickup keeps an ARRIVED navigation continuation across paid inventory-scan BUDGET yields without re-reserving its released chunk domain. The native last-slot regression saturates CHUNK_DEMANDS after arrival, then requires the original transfer and exact placement/material accounting within the unchanged deadline. Non-budget outcomes cancel that continuation; native transfer proximity and authority remain independently checked.
A source-loss witness removes the real allocated barrel stack during retained ARRIVED/BUDGET, observes and reconciles that loss, and requires navigation request/domain-cache release with the original assignment and unrelated property intact. Restoring only that same removed stack must permit exact completion; a missing source/location cancels the continuation before MATERIALS/RECONCILING waits.

Construction may reuse another admitted owner's complete charged site coverage, never native readiness alone. Every required center must remain admitted and entity-ticking at effect guards. The shared-site regression exhausts descriptor capacity, proves analysis proceeds, withdraws the covering owner, and requires no material/cursor change until ordinary domain admission can resume.
An existing own construction demand must follow work priority changes even while shared coverage is ready. Same-topology, same-lane priority refresh updates eviction metadata in place, preserving charged leases and protected native tickets. Raising priority must resist a lower-priority competitor; lowering it must permit eviction. Coverage-withdrawal fixtures explicitly release the real grant rather than using priority changes as an implicit withdrawal.

Cargo dependency loading is separate from executor authority: clean restore may release an unloaded courier's assignment while retaining UNKNOWN IN_TRANSIT coverage. Reconciliation can load only the original ALIVE citizen/epoch and owned cargo without conflicting assignment; it cannot move, extract, deposit or consume. `deliverySmoke` proves the same courier reloads and delivers the original 16 items exactly once without replacement extraction.

Delivery CAPACITY preflight with no owned delivery or allocated citizen cargo releases the courier after exact navigation/load-domain cleanup; this lets that courier drain stock blocking the original recipient. Cargo-bearing waits retain the original worker. `deliverySmoke` requires one courier to move 64 blocking cobblestone before the original 20 planks progress, without quota/deadline relaxation or artificial inventory removal.

Shutdown first detaches native citizen/admission callbacks, then closes physical owners and charged chunk domains while the core is still RUNNING. Legitimate cancellation bookkeeping completes before STOPPING closes the mutation gate and the verified clean checkpoint is written. Cleanup exceptions propagate; a secondary checkpoint failure cannot overwrite the first scale failure. Existing construction cancel/clean restart fixtures exercise the actual wrapper, not a copied shutdown order.

`dedicatedSmoke` launches a production-only server, reads real metrics, and observes runtime release. Then separate marked disposable instances with missing DTO/clean marker, missing DTO/corrupt marker, and corrupt DTO/clean marker verify startup refusal, command refusal, and unchanged original bytes after a normal stop. The native suite additionally verifies root migration/backup, late death veto, and drop custody; the recovery runner verifies real interruption/restart boundaries.

## Integrated lifecycle and identity-history proofs

```text
cmd /c gradlew.bat :colonyloom-neoforge:integratedSmoke -PcolonyloomIntegratedRoot=<absolute empty owner-marked directory> --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:identityOverflowSmoke --no-daemon --console=plain
```

The integrated runner requires a pre-created regular marker file named `colonyloom-integrated-lifecycle-owner-root`; its trimmed content must be a unique 16–128 character token. The directory must contain only that marker, and the runner never deletes or accepts EULA terms. It creates `saves/`, drives one graphical client through A1 → isolated B → reopened A2, and writes the report plus stdout/stderr under `build/reports/colonyloom/integrated-<timestamp>/`.

The fixture chooses citizen coordinates from the authoritative server terrain, moves the real owner into interaction range through a public command, and transfers seven stairs through the native NPC inventory menu. A2 must restore the exact startup active clock and original UUID/epoch/cargo; subsequent loaded ticks may advance that clock. Every world stops normally with an exact matching clean checkpoint and runtime-release witness. The production summary screenshot is captured from the Minecraft framebuffer under the root's `screenshots/` directory. Creative provisioning is dev-only technical proof, not Gate G.

The identity overflow runner uses marked disposable dedicated worlds and three real JVM phases (`initialize`, `exercise`, `verify`) to prove the scoped 600-history cap, quarantined late retired embodiments, property preservation and clean restart. Its evidence is under `build/reports/colonyloom/identity-overflow-<timestamp>/`. These runners are technical acceptance only; they do not close Gate G or establish playable survival recruitment.

`firstMutationSmoke` uses the public founding command in a virgin marked world: the first mutation creates a durable dirty marker, the canonical colony is still absent from the DTO, then a genuine halt(97) occurs. A same-world restart refuses a new mutation, creates no DTO, and preserves marker bytes after a normal stop. The scenario does not delete a file from an accepted world to substitute for the first-mutation boundary.

## Platform and 300-citizen economy

```text
cmd /c gradlew.bat :colonyloom-neoforge:platformSmoke --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:managementSmoke -PcolonyloomManagementCalibration=true --no-daemon --console=plain
cmd /c gradlew.bat :colonyloom-neoforge:scaleSmoke -PcolonyloomProfile=scale300 -PcolonyloomScaleProfile=<platform/frozen-profile.json> -PcolonyloomScaleStockMeasurements=<storage/world/colonyloom-supply-metrics-calibrate.json> -PcolonyloomScaleNativeStockMeasurement=<storage/world/colonyloom-supply-metrics-calibrate.json> -PcolonyloomScaleViewMeasurement=<management/view-calibration.json> --no-daemon --console=plain
```

Obtain paths from the logs of **current** completed runners, not a previous developer's timestamp. Scale parameters have no local report defaults. Platform baseline → 30 → 100 → 300 are sequential; measured computational counts are frozen at the full-duration 30-citizen barrier. Native graph/storage and graphical view calibration include 300 s warmup + 600 s measurement and positive real unit samples. After revoke/reconnect proofs, `managementSmoke -PcolonyloomManagementCalibration=true` maintains a real server and two clients with four ordinary-ACK views on each. Short exercise/verify phases or ordinary UI smoke are useful for diagnostics, not final scale prerequisites.
Platform/scale fixtures found full 128×128 territories sequentially with one actor, observing the real `FoundingTerritoryValidation.CLIENT_WINDOW_TICKS` between public commands. Production per-tick/per-client admission is not disabled for setup; setup waiting is excluded from warmup/measurement.

Source/config/content hashes of all prerequisites must match the checkout; a mismatch is refused before the load run. Code/content/configuration must not change during measurement. A change between phases also ends the run with refusal. Do not run independent load runs simultaneously on one host; external load is recorded in the report, and other people's processes must not be stopped automatically.

`gradle/acceptance-profile.json` fixes durations, population/scenarios, and existing verification thresholds **before** the run. Current production limits and per-unit measured costs are stored in the frozen profile; zero samples do not calibrate a category. Mean/p95/p99/p999 latency, critical deadline, stock freshness, bounded state, paused clocks, and completion of solvable goals are checked together and do not replace each other.

## Diagnostics are not acceptance

Platform: `-PcolonyloomPlatformDiagnostic=true`, `-PcolonyloomPlatformWarmupSeconds=<seconds>`, `-PcolonyloomPlatformMeasureSeconds=<seconds>`, `-PcolonyloomPlatformScenario=baseline,idle30,...`.

Scale: `-PcolonyloomScaleDiagnostic=true`, `-PcolonyloomScaleWarmupSeconds=<seconds>`, `-PcolonyloomScaleMeasureSeconds=<seconds>`, `-PcolonyloomScaleScenario=economy,...`. Even a diagnostic higher-population run requires a genuinely measured, source-matched prerequisite profile.

A short/partial/diagnostic result is never accepted as a full barrier. Do not turn a failed profile into a passed one by changing thresholds after observation.

Save tail metrics are separate: `SAVE_WORLD` — synchronous `saveEverything`, `SAVE_FLUSH` — synchronous pending-I/O flush, `SAVE_ENCODE` — DTO capture/encode, `SAVE` — the full explicit durable checkpoint, `COMPACTION` — checkpoint/retirement/new snapshot outside the managed tick. Nested timers **are not summed**. Vanilla autosave obtains current owner-thread authority each time; the explicit envelope uses the already captured snapshot. The force/readback/marker order is not weakened to reduce MSPT.

## Preserving evidence

Preserve `manifest.json`, `report.json`, the frozen profile, individual observations/stdout/stderr, release JAR hashes, and a complete checkout/config snapshot. Move runtime reports from ignored build directories to a release archive outside the transient checkout; do not add the server world or development fixtures to the release JAR. After gameplay/effect changes, repeat the relevant crash policies and full profile; an old platform certificate does not prove a new load.


## Alpha 4 and 5 settlement runs

Use a previously accepted local EULA file and disposable saves only. Run the server task with Java 21.

```text
gradlew.bat --offline :colonyloom-neoforge:runServer -PvillageSeed=1 -PcolonyloomEulaFile=<absolute-path-to-existing-eula.txt> -PvillageExplore=crew
```

The optional villageSeed property creates a new local server on the loopback interface. Each run uses a fresh directory under the module build directory. The seed probe inspects actual blocks and controls at server start, then activates the street and counts residents. A pass requires VILLAGE_RESULT with PASS, no server exceptions and successful shutdown. The process exit code alone is insufficient.

| villageExplore | Coverage |
|---|---|
| false | New world, start village and live residents |
| true | Additional generation when distant chunks become active |
| work | Remove a wall log and a high stair, repair using available resources, advance to night and check occupied beds |
| build | Same site with a dirt obstacle and a reset building order, verify clearing, replacement, growth and sleep |
| crew | Remove the hall logs and stairs, add a second post, provision both builders with real logs and stairs, require both to place blocks | 
| mind | Observe interests, practice, real bed occupancy and wake-up across time changes. Count only activities being performed |
| supply | Set up a staffed wood post with one log. Remove planks from the caravan and damage the hall. Require actual planks in the repaired hole, crafting experience and a recorded service |
| alarm | On an isolated platform, a stationary pillager injures a civilian. An armed resident must respond and defeat it, while the civilian flees. Both must survive |

The work fixtures intentionally alter only the disposable world after inspecting its natural start. They adjust the time of day, simulation speed and building interval. They are unsuitable for measuring survival balance or wall-clock build duration.

## Alpha 6

Supply a path to the server owner's existing accepted EULA file. Each run creates a fresh world. Replace MODE with a case below. Check VILLAGE_RESULT and a clean world save in addition to the Gradle exit status.

```powershell
.\gradlew.bat --offline :colonyloom-neoforge:runServer -PvillageSeed=1 "-PcolonyloomEulaFile=C:/path/to/eula.txt" -PvillageExplore=MODE
```

Modes include `forestry` (axe made from raw wood, harvest with real wear), `industry` (supply), `routes` (movement), `tpsTown` (500 ticks), `tpsLong` (2,000 ticks) and `tps` (no additional staffing). [Results](ru/alpha6-tests.md).
