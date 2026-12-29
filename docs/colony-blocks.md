# Colonyloom — buildings, construction and windows

[Russian](ru/colony-blocks.md) · [Life simulation](life-simulation.md) · [Resident outfits](outfits.md)

**Revision:** 0.4 · 17 November 2026. Author: teen_pro_YT.

The controls follow the MineColonies idea: the mod has no key bindings. A colony starts with the Town Hall block, every trade has its own building block, resident builders raise the buildings, and everything about a resident is one right-click away. Models, windows and code are our own: only the list of buildings and the general idea come from MineColonies.

Colonies and citizens still belong to the base mod (author: Kristalik). None of its files are changed. Building construction is a separate system and does not use the base mod's construction engine.

---

## 1. Citizen window

Right-click a citizen or a child to open the window:

- the resident on the left, tab buttons below;
- **General**: colony, profession, current activity, mood, inspiration, pregnancy, health;
- **Needs**: rest, recreation, social, hygiene, food, and what the mood is made of;
- **Health**: conditions with stage, severity and immunity;
- **Character**: traits, skills, notable genes;
- **Family**: relatives, friends and rivals with opinions;
- **Journal**: this resident's latest events.

Colony members of any rank and operators (level 2) can see the window. Only the owner and managers get the **Inventory** button.

If life is switched off, or the citizen has no life record yet, a right-click opens the inventory as in the base mod.

## 2. Buildings

The mod has 51 buildings: the whole MineColonies list. Every building is a block with a 3D model. The blocks sit in the "Colonyloom" creative tab, face the player when placed and are mined with an axe.

All recipes share one shape (crafting table, 3×3): three logs on top; planks, an item, planks in the middle; three cobblestone at the bottom. The item in the centre tells the buildings apart.

| Building | ID | Profession | Recipe centre | Structure (W×D×H) | Blocks |
|---|---|---|---|---|---|
| Town Hall | `colonyloom:town_hall` | — | campfire | 13×11×8 | 419 |
| Builder's Hut | `colonyloom:builder_hut` | Builder (`colonyloom:builder`) | stone pickaxe | 9×7×5 | 166 |
| Carpenter's Workshop | `colonyloom:carpenter_hut` | Carpenter (`colonyloom:carpenter`) | crafting table | 9×7×4 | 142 |
| Courier's Hut | `colonyloom:courier_hut` | Courier (`colonyloom:courier`) | chest | 7×7×5 | 129 |
| Infirmary | `colonyloom:infirmary` | Doctor (`teen_pro_yt:doctor`) | any bed (wool on top) | 9×9×6 | 221 |
| Residence | `colonyloom:residence` | — | any wooden door | 11×9×6 | 267 |
| Tavern | `colonyloom:tavern` | — | bread | 11×11×8 | 364 |
| Warehouse | `colonyloom:warehouse` | — | barrel | 11×11×8 | 366 |
| Farm | `colonyloom:farmer` | Farmer (`teen_pro_yt:farmer`) | wooden hoe | 9×10×4 | 77 |
| Fisher's Hut | `colonyloom:fisherman` | Fisher (`teen_pro_yt:fisher`) | fishing rod | 7×7×5 | 129 |
| Lumberjack's Hut | `colonyloom:lumberjack` | Lumberjack (`teen_pro_yt:lumberjack`) | stone axe | 7×7×4 | 111 |
| Mine | `colonyloom:miner` | Miner (`teen_pro_yt:miner`) | iron pickaxe | 9×7×4 | 142 |
| Quarry | `colonyloom:quarry` | Quarrier (`teen_pro_yt:quarrier`) | stone shovel | 9×10×4 | 76 |
| Smeltery | `colonyloom:smeltery` | Smelter (`teen_pro_yt:smelter`) | furnace | 9×7×4 | 143 |
| Stone Smeltery | `colonyloom:stone_smeltery` | Stone Smelter (`teen_pro_yt:stone_smelter`) | stone | 9×7×4 | 143 |
| Bakery | `colonyloom:baker` | Baker (`teen_pro_yt:baker`) | wheat | 9×9×6 | 221 |
| Cookhouse | `colonyloom:cook` | Cook (`teen_pro_yt:cook`) | bowl | 11×9×6 | 265 |
| Kitchen | `colonyloom:kitchen` | Chef (`teen_pro_yt:chef`) | smoker | 9×9×6 | 221 |
| Stonemason's Yard | `colonyloom:stonemason` | Stonemason (`teen_pro_yt:stonemason`) | stonecutter | 9×7×4 | 142 |
| Crusher | `colonyloom:crusher` | Crusher (`teen_pro_yt:crusher`) | gravel | 7×7×4 | 111 |
| Sifter's Shed | `colonyloom:sifter` | Sifter (`teen_pro_yt:sifter`) | string | 7×7×4 | 111 |
| Glassworks | `colonyloom:glassblower` | Glassblower (`teen_pro_yt:glassblower`) | glass | 9×7×4 | 142 |
| Dye Works | `colonyloom:dyer` | Dyer (`teen_pro_yt:dyer`) | cauldron (wool on top) | 9×7×4 | 141 |
| Fletcher's Workshop | `colonyloom:fletcher` | Fletcher (`teen_pro_yt:fletcher`) | feather | 7×7×4 | 112 |
| Smithy | `colonyloom:blacksmith` | Blacksmith (`teen_pro_yt:blacksmith`) | iron ingot | 9×7×4 | 143 |
| Mechanic's Workshop | `colonyloom:mechanic` | Mechanic (`teen_pro_yt:mechanic`) | redstone | 9×7×4 | 142 |
| Concrete Mixer | `colonyloom:concrete_mixer` | Concrete Mixer (`teen_pro_yt:concrete_mixer`) | any sand | 7×7×4 | 111 |
| Alchemist's Laboratory | `colonyloom:alchemist` | Alchemist (`teen_pro_yt:alchemist`) | glass bottle | 9×9×6 | 220 |
| Enchanter's Tower | `colonyloom:enchanter` | Enchanter (`teen_pro_yt:enchanter`) | book | 7×7×12 | 253 |
| Plantation | `colonyloom:plantation` | Planter (`teen_pro_yt:planter`) | sugar cane | 9×10×4 | 76 |
| Flower Garden | `colonyloom:florist` | Florist (`teen_pro_yt:florist`) | flower pot | 7×8×4 | 68 |
| Compost Yard | `colonyloom:composter` | Composter (`teen_pro_yt:composter`) | composter | 7×8×4 | 68 |
| Apiary | `colonyloom:beekeeper` | Beekeeper (`teen_pro_yt:beekeeper`) | any small flower | 7×8×4 | 68 |
| Sheepfold | `colonyloom:shepherd` | Shepherd (`teen_pro_yt:shepherd`) | shears | 9×10×4 | 78 |
| Cowshed | `colonyloom:cowboy` | Cowhand (`teen_pro_yt:cowhand`) | leather | 9×10×4 | 78 |
| Pigsty | `colonyloom:swineherd` | Swineherd (`teen_pro_yt:swineherd`) | carrot | 9×10×4 | 78 |
| Chicken Coop | `colonyloom:chicken_herder` | Poulterer (`teen_pro_yt:chicken_herder`) | wheat seeds | 7×8×4 | 70 |
| Rabbit Hutch | `colonyloom:rabbit_hutch` | Rabbit Keeper (`teen_pro_yt:rabbit_herder`) | dandelion | 7×8×4 | 70 |
| Stable | `colonyloom:stable` | Stablehand (`teen_pro_yt:stablehand`) | hay block | 11×10×4 | 113 |
| Guard Tower | `colonyloom:guard_tower` | Guard (`teen_pro_yt:guard`) | stone sword | 7×7×9 | 198 |
| Barracks | `colonyloom:barracks` | Soldier (`teen_pro_yt:soldier`) | iron sword | 13×11×8 | 423 |
| Barracks Tower | `colonyloom:barracks_tower` | Soldier (`teen_pro_yt:soldier`) | shield | 9×9×16 | 476 |
| Gatehouse | `colonyloom:gatehouse` | Gatekeeper (`teen_pro_yt:gatekeeper`) | any fence gate | 9×9×7 | 266 |
| Archery Range | `colonyloom:archery` | Archer (`teen_pro_yt:archer`) | bow | 9×12×4 | 81 |
| Combat Academy | `colonyloom:combat_academy` | Knight (`teen_pro_yt:knight`) | armor stand | 11×12×4 | 85 |
| Library | `colonyloom:library` | Scholar (`teen_pro_yt:scholar`) | bookshelf | 11×9×7 | 294 |
| School | `colonyloom:school` | Teacher (`teen_pro_yt:teacher`) | paper | 11×9×6 | 264 |
| University | `colonyloom:university` | Researcher (`teen_pro_yt:researcher`) | lectern | 13×11×8 | 421 |
| Graveyard | `colonyloom:graveyard` | Undertaker (`teen_pro_yt:undertaker`) | bone | 9×10×2 | 35 |
| Mystical Site | `colonyloom:mystical_site` | — | lapis lazuli | 5×6×4 | 44 |
| Nether Mine | `colonyloom:nether_worker` | Nether Miner (`teen_pro_yt:nether_worker`) | obsidian | 5×6×5 | 53 |

Common rules:

- a building can only stand on its own colony's land. The owner, a manager or an operator may place it;
- a right-click opens a book window: facts on the left, buttons on the right. Every colony member can look; the owner and managers can press buttons;
- **"Hire: …"** is there for buildings with a profession. The chosen resident gets the building's profession through the base mod's `colonyloom citizen assign` command. A profession cannot be removed, only changed;
- hiring does not wait for the structure to be built.

What the professions do today:

| Profession | What it does |
|---|---|
| Builder | raises buildings (section 4) |
| Doctor | tends the sick; care near an infirmary works better |
| Courier, carpenter | work by the base mod's rules |
| The other 41 | the profession is assigned and shown in windows, but has no work of its own yet |

## 3. Town Hall

**Placed outside any colony**, it founds one:

- the territory is a square with a side of `2 × townHallRadius` (64 × 64 by default) centred on the hall;
- the name is the item's name if it was renamed on an anvil, otherwise "<player>'s Colony";
- the first citizens appear nearby: `starterCitizens` (4 by default);
- the colony ID arrives in chat and is copied on click;
- if the base mod refuses (another colony nearby, spawn protection, colony limit), the block is not placed and stays in hand, and the reason is shown in chat.

**Placed inside your own colony**, the block binds to it.

**A right-click** opens the colony book. Bookmarks on the left:

| Bookmark | What it shows |
|---|---|
| Overview | residents and children, average mood, the sick, buildings and builders, the mayor and the mayor's plan, the hall's own structure |
| Residents | a list with professions; a name on the right opens the citizen window |
| Buildings | every colony building in loaded chunks and its state |
| Health | conditions and pregnancies |
| Relations | couples, families, friends and rivals |
| Journal | colony events, 25 entries per page |

The **Management** button on the Overview bookmark opens the base mod's window (members and rights).

Breaking the hall does not remove the colony. Place a hall inside the territory again and it binds to the same colony. The mayor is reset.

## 4. Construction

Every building has a structure: a house, a shed, a tower, a yard or a shrine. Sizes and block counts are in the table above.

### 4.1. How to build

1. Place the building block. The structure rises **behind** the block: the block stays outside, left of the door, like a sign. The building window shows the size of the plot. Plots must not overlap: if another building's block stands on the plot, or the plot touches a structure that is already ordered, construction cannot be ordered, and a warning arrives in chat when the block is placed.
2. Press **"Build this building"** in the building window. Yellow-and-black tape appears around the site.
3. Hire a builder in the Builder's Hut.
4. Put materials into chests or barrels.

Builders work in the daytime, 6:00 to 17:00. First they clear the site from the top down, then they place blocks from the ground up. When everything is done the tape disappears, and "Built" arrives in the journal and in chat.

A colony builds one building at a time, the earliest order first. The others wait in the queue.

### 4.2. Materials

The building window shows what is needed and how much of it lies in the chests. A builder takes any fitting item and then tries to keep taking the same one, so that walls do not come out patchy.

| Material | What fits (item tag `colonyloom:structure/…`) |
|---|---|
| stone or bricks (`stone`) | cobblestone, stone, stone bricks, bricks, andesite, diorite, granite, deepslate, tuff, sandstone and the like |
| planks (`planks`) | any planks |
| logs (`log`) | any logs and wood |
| glass (`glass`) | glass of any colour |
| slabs (`slab`), stairs (`stairs`), fences (`fence`) | any wooden ones |
| fence gate (`gate`) | any fence gate |
| wool (`wool`), beds (`bed`) | any colour |
| torches (`torch`) | torch, soul torch |
| chests (`chest`) | chest, barrel |
| crafting table (`crafting_table`), hay bale (`hay`) | only these |
| furnaces (`furnace`) | furnace, smoker, blast furnace |
| bookshelves (`bookshelf`) | bookshelf, chiseled bookshelf |

Where a builder takes items from: chests and barrels on the plot, and up to 2 blocks around it, of the Warehouse, the Courier's Hut, the Builder's Hut, the Town Hall and the site itself. The list of containers is refreshed every 5 seconds.

When a material is missing the builder waits and says what is needed. The building window shows it too: "The builders are waiting for: …".

### 4.3. Rules

- Items are real: every placed block is one item from a chest. With `freeMaterials = true` no items are needed.
- Only simple blocks are cleared: hardness up to 3 (dirt, stone, wood, ores), no block entities. A builder never touches chests, furnaces, obsidian or other colony buildings. Broken blocks drop their items.
- If a block's place is taken by something that must not be broken, the block is skipped. The window shows how many were skipped.
- If somebody alive stands in the cell, the builder waits and skips the block after 40 attempts.
- A block that already stands and fits the material is left alone and costs nothing, both while clearing and while building. A player may help by hand.
- Crops are never cleared.
- **"Cancel construction"** removes the tape. Placed blocks stay.
- **"Finish and repair"** on a finished building walks the structure again: it places the missing blocks and keeps the ones that stand right.
- Breaking the building block removes the tape; the structure stays.
- There are no doors: the doorway is empty so that residents walk through freely. Pens (Sheepfold, Cowshed, Pigsty, Chicken Coop, Rabbit Hutch, Stable) get a fence gate in the doorway so that the animals stay in. A pen built before this version gets its gate after "Finish and repair".
- Construction needs residents' lives switched on (`[life] enabled = true`).

Structures are designed for level ground. On a slope the floor may hang in the air or cut into the hill.

## 5. The mayor

The Overview bookmark of the town hall has an **"Appoint a mayor"** button. Any adult resident can become the mayor. A mayor gives the second way to build: you do not place buildings yourself, you only keep the warehouse supplied.

Once per `mayorIntervalTicks` (10 seconds by default) the mayor takes one action:

1. hires a resident without a profession into a building that has no worker at all (a builder first);
2. waits if something is under construction;
3. orders construction for a building that stands unbuilt (including those you placed);
4. picks the next building the colony needs, gets its block, finds a place and puts it down;
5. once nothing else is needed, orders the town hall's own structure.

What the mayor considers needed, in this order:

| Building | When |
|---|---|
| Builder's Hut | always |
| Residence | one per 4 residents |
| Warehouse | always |
| Farm | from 4 residents |
| Courier's Hut | from 5 |
| Tavern, Infirmary, Lumberjack's Hut | from 6; the infirmary earlier if somebody is sick |
| Carpenter's Workshop, Mine, Cookhouse | from 8 |
| Guard Tower, Library | from 10 |
| Bakery, Smeltery, School | from 12 |
| Smithy, Fisher's Hut | from 14 |
| Sheepfold, Stonemason's Yard | from 16 |
| Barracks | from 20 |
| University | from 24 |

The other buildings are up to the player.

The mayor takes a building block from the colony's containers: either a ready block, or all the items of its recipe (3 logs, 2 planks, 3 cobblestone and the centre item). If something is missing, the Overview bookmark says: "Mayor's plan: … missing: …". The mayor then tries the next building on the list.

The mayor looks for a place around the town hall, nearest first: level ground (at most 1 block of difference), no water, fully inside the colony and at least 2 blocks away from other buildings. The building faces the town hall. If there is no place: "no flat free place on the colony land".

The mayor can be changed or dismissed. The mayor's decisions go to the colony journal.

## 6. Particular buildings

### 6.1. Warehouse and Courier's Hut

Chests and barrels by them serve two systems:

- **construction** — with no buttons at all (section 4.2);
- **the base mod** — after the **"Connect the chests"** button: every chest and barrel on the building's plot (up to 24) is registered as `warehouse` (`colonyloom storage register`). That is where residents take food.

The Warehouse structure has six chests. Once the warehouse is built, press "Connect the chests" again: the new chests join the colony storage.

### 6.2. Carpenter's Workshop

Put a crafting table and a barrel within 2 blocks and press **"Connect workshop"**. The barrel is registered as `workshop`, then the base mod's workshop is created (`colonyloom building register`). Carpenters get their workplace.

### 6.3. Builder's Hut

Shows the colony's current site and how far it is.

### 6.4. Infirmary

- Hires doctors. Residents with the best medicine skill come first in the list.
- Shows the sick and whether they are waiting for care.
- Care within 10 blocks of an infirmary works better: quality × 1.25 and +0.05.
- The sick walk to the infirmary by themselves and get basic care there even without a doctor.

### 6.5. Places for free time

The Library, School and University blocks count as places to read, the Tavern as a place for music, the Mystical Site as a gathering place, like a bell. The library and university structures hold real bookshelves; a residence holds four beds.

## 7. Work of the trades

A resident with a profession works at a **finished** building of that profession. With several such buildings the workers are shared among them in turn. In working hours (06:00–17:00) the resident comes to the door of the building and then acts on their own: walks to the field, a tree, the water or the furnace and takes and puts real items. With nothing to do the worker waits by the building, after half a minute goes on a break (a minute and a half of leisure) and then checks again. What the worker is doing right now is shown next to their name in the building window and in the activity line of the resident window.

**The workers' basket.** What a worker carries (the harvest, logs, the catch, raw materials from the warehouse) lies in the basket of the building: 9 slots, kept in the building block and dropped when the block is broken. The window shows how many items are in it. The resident's own inventory is not used: the base mod owns it (meals, couriers' loads).

**Where things go.** Finished goods are carried to the warehouse: the chests and barrels of the nearest Warehouse or Courier's Hut. Without a warehouse the worker puts them into the chests of their own building. When everything is full the worker says so and waits. Bread in a warehouse connected with "Connect the chests" is eaten by the base mod's residents.

**Tools** go into the chest of the building. A fishing rod and shears are required; a hoe and an axe are not, but they make the farmer and the lumberjack twice as fast. Tools wear out. A worker never spends the last point of durability: the tool does not break and can be repaired.

**Skills.** Every action gives experience: the farmer, herder and fisher learn farming, the lumberjack athletics, the craftsmen crafting (the dyer arts), and deliveries to the warehouse hauling. Skill makes the work up to twice as fast.

| Building | Work |
|---|---|
| Farm | Ploughs the field inside the fence (33 cells) and sows seeds from the farm chest or the warehouse: wheat, beetroot, carrots, potatoes and crop seeds from other mods (in stripes when there are several kinds). Ripe crops are harvested and replanted at once. Grass and flowers on the field are cleared. With bone meal in the farm chest the crops are fertilized. |
| Lumberjack's Hut | Looks for wild trees within 24 blocks: a trunk on the ground with leaves the player did not place. Fells the whole tree from the bottom up (up to 96 logs) and plants a sapling of the same tree. After one and after three minutes it comes back to the stump, picks up fallen saplings, sticks and apples and plants more. Trees on building plots and outside the colony are left alone. Stops when the building and the warehouse hold 192 logs. |
| Fisher's Hut | With a fishing rod from the chest it looks for water within 16 blocks (not a puddle: at least 8 water cells around), stands on the shore and fishes. A bite every 20–40 seconds; the catch follows the vanilla fishing table without treasure. Stops at 64 fish. |
| Sheepfold, Cowshed, Pigsty, Chicken Coop, Rabbit Hutch | Bring two animals into the pen. The herder works across the fence: feeds a pair with what the animal eats (wheat, carrots, seeds; from the chest or the warehouse), breeds the herd up to its limit — 16 head in a large pen, 4 in a small one — and slaughters surplus adults for meat. Picks up everything lying in the pen: wool, eggs, feathers, meat. Sheep are sheared with shears from the chest, cows are milked into empty buckets from the chest. Named and leashed animals are never touched. |
| Bakery, Cookhouse, Kitchen, Smeltery, Stone Smeltery, Glassworks, Crusher, Sifter's Shed, Stonemason's Yard, Dye Works, Fletcher's Workshop, Compost Yard, Concrete Mixer, Smithy, Mechanic's Workshop | The craftsman follows the book of recipes of the building (shown in its window) and makes every product that is below 64 (1–4 for tools and armour). Raw materials come from the chests of the building, and what is missing is fetched from the warehouse. Building materials (stone, planks, logs, glass, wool, chests) and seeds are never taken from the warehouse: put them into the chests of the building itself, so that the craftsman does not take what the builders and farmers need. Furnaces need fuel: coal or charcoal (one for 8 items) or wood from the chest of the building (one per item). Goods go to the warehouse 16 at a time. Intermediate goods (gravel at the Crusher, glass at the Glassworks) stay at the building, 16 of each. |
| Others | No work of their own yet: in the daytime the worker keeps watch at the building. |

What the craftsmen make: bread from 3 wheat, cookies, pumpkin pie, cake; cooked meat, fish and baked potatoes; mushroom, beetroot and rabbit stew, golden carrots, bowls; ingots from raw ores and ores, charcoal; stone from cobblestone, bricks, terracotta, smooth sandstone; glass, glass panes, bottles, tinted glass; gravel from cobblestone and sand from gravel; flint, nuggets, clay, seeds and nether quartz from gravel, dirt, sand and soul sand (by chance); stone bricks, slabs, stairs, walls, mossy and chiselled blocks, polished granite, diorite and andesite; dyes from flowers and their mixes; arrows, bows, fishing rods, sticks, spectral arrows; bone meal; concrete powder and concrete of 16 colours; shears, buckets, iron tools and armour; rails, lanterns, chains, iron bars, hoppers, pistons, levers, redstone torches.

Work goes on while the resident has working hours, is healthy and residents' lives are switched on. After a server restart the basket stays and the current action starts over.

## 8. 3D block models

The models are ordinary Minecraft block-model JSON, 8–35 cuboids each:

```
assets/colonyloom/models/block/<block>.json
assets/colonyloom/textures/block/<block>.png
assets/colonyloom/blockstates/<block>.json
```

They open in Blockbench: File → Open Model, the Java Block/Item format. What matters when editing:

- a model must stay inside its block (0..16 on every axis) because the collision shape is a full cube;
- the front of a model faces north; `blockstates` does the turning;
- the texture is square with no transparent pixels on faces;
- cuboids may only be rotated by 22.5° or 45° around one axis.

The tape (`colonyloom:construction_tape`) is a block with no item: a post and up to four ribbons toward its neighbours. You can walk through it, it breaks in one hit and drops nothing.

## 9. Settings

The file is `colonyloom-life-server.toml` in the world's `serverconfig` folder.

| Section | Key | Default | Range | Meaning |
|---|---|---|---|---|
| `[colony]` | `townHallRadius` | 32 | 8..64 | half of the side of a new colony |
| `[colony]` | `starterCitizens` | 4 | 0..16 | citizens who arrive when a colony is founded |
| `[construction]` | `ticksPerBlock` | 10 | 1..200 | ticks one builder spends on one block |
| `[construction]` | `freeMaterials` | false | — | builders and the mayor spend no items |
| `[construction]` | `mayor` | true | — | mayors act |
| `[construction]` | `mayorIntervalTicks` | 200 | 20..12000 | ticks between a mayor's decisions |

A builder with construction skill 8 or more places two blocks at a time, from 16 three. The skill gains 1 point per block.

## 10. How it is wired

- Blocks, items, the block entity and the tab are registered in `LifeMod` with its own `DeferredRegister` instances under the `colonyloom` namespace. Professions live in `data/teen_pro_yt/colonyloom/professions/`: the base mod reads them from every namespace.
- Structure plans come from `BuildDesigns` (the core layer, no Minecraft): a list of cells to clear and cells to fill with a material. Turning is done in quarter turns around the building block.
- `ColonySites` runs construction: a queue per colony, the tape, the search for containers, block placement. The building's block entity stores the colony, the stage (none, building, done), the current cell and the chosen items.
- A builder works through the life simulation: the `LifePort.job` port gives a workplace, and the brain starts the `colonyloom:work_site` activity (purpose `work`) in working hours. Blocks are placed while the builder is on site.
- `ColonyMayor` runs the mayor: one action per interval, at most 48 candidate places at a time.
- `ColonyJobs` runs the work: every 5 seconds it shares the workers among the finished buildings, every half second it makes one step for each worker. The roles are `WorkFarm`, `WorkWood`, `WorkFish`, `WorkHerd`, `WorkCraft` and `WorkPost`. The book of recipes and the decisions "what next" and "how many head to keep" live in the core layer (`CraftBook`, `CraftPlan`, `HerdPlan`) and are covered by tests.
- The `LifePort.job` port gives the brain a pair "activity and place" (`Job`). Every trade has its own activity: `colonyloom:work_site`, `work_farm`, `work_wood`, `work_fish`, `work_herd`, `work_craft`, `work_post`.
- Searches are bounded: at most 128 columns per step when looking for trees and 96 when looking for water, at most 96 logs per tree and 64 animals per pen.
- The server builds the windows (`ColonyBuildings`, `ColonyHall`): rows, buttons and bookmarks arrive in the `building` packet, a press goes back in `building_action`. The server rechecks the distance (8 blocks), the colony and the rank.
- A block placed by a player goes through a `BlockEvent.EntityPlaceEvent` handler at LOWEST priority. A right-click on a citizen is a `PlayerInteractEvent.EntityInteract` handler at HIGH priority.

## 11. Not done yet

- Work of their own for the miner, quarry, plantation, florist, beekeeper, stable, alchemist, enchanter, guards, scholars, teacher, undertaker and nether worker: for now they keep watch at the building.
- The base mod's couriers do not carry the craftsmen's goods: the craftsmen carry them themselves.
- Building levels.
- Doors, and stairs inside towers.
- Choosing a place on slopes.
- Moving or removing a colony through a block, and removing a profession.
