# Colonyloom — resident outfits from Blockbench 3D models

[Russian](ru/outfits.md) · [Life simulation](life-simulation.md)

**Status:** `feat/resident-life` branch from `dev`. **Revision:** 1.0 · 9 November 2026. Author: teen_pro_YT.
The base mod's code is not modified: outfits are a separate render layer plus our own files inside the mod.

Colony citizens and colony children wear outfits — 3D models made in [Blockbench](https://www.blockbench.net/). An outfit moves with the body: it steps with the legs, swings with the arms and turns with the head; it can hide body layers and replace the skin. Everything ships **inside the mod**; no datapacks or resource packs are needed.

---

## 1. What ships with the mod

| Outfit | Model | Worn by |
|---|---|---|
| `colonyloom:settler_tunic` | `models/settler_tunic.geo.json` (Bedrock) | adult and elder citizens |
| `colonyloom:settler_tunic_dark` | same model, another skin | adult and elder citizens |
| `colonyloom:farmer_straw` | `models/farmer_straw.bbmodel` (Blockbench 5, embedded texture) | adult citizens, straw hat |
| `colonyloom:apron_scarf` | `models/apron_scarf.bbmodel` (Blockbench 4, embedded texture) | adult and elder women |
| `colonyloom:child_cap` | `models/child_cap.geo.json` (Bedrock) | colony children |

Each outfit has its own 64×64 skin with a human face and hands, replacing the zombie texture the base mod uses for citizens.

## 2. How an outfit is chosen

The server builds a profile: **kind** (`citizen` — a base-mod citizen, `child` — a colony child), **sex** (`male`/`female`), **stage** (`baby`, `child`, `teen`, `adult`, `elder`) and **profession** (a base-mod profession ID or `none`). One of the fitting outfits is picked by weight with the life UUID as the seed, so the same resident always wears the same thing; the outfit changes only with the profile (for example when a child grows up or a citizen changes profession).

Players receive the choice as the `teen_pro_yt:outfit` packet when they start seeing the resident.

## 3. Where the files live

Sources: `colonyloom-minecraft/src/main/resources/colonyloom/outfits/`. In the JAR: `colonyloom/outfits/`.

```
colonyloom/outfits/
  index.txt                  definition files, one per line, # starts a comment
  settler_tunic.json         an outfit definition → ID colonyloom:settler_tunic
  models/*.bbmodel|*.geo.json
  textures/*.png
  skins/*.png
```

All paths inside definitions are relative to `colonyloom/outfits/`: lowercase Latin letters, digits, `_ . / -`, no `..`.

### Outfit definition

```json
{
  "schemaVersion": 1,
  "model": "models/carpenter_apron.bbmodel",
  "texture": "textures/carpenter_apron.png",
  "skin": "skins/carpenter.png",
  "hide": ["hat"],
  "translucent": false,
  "weight": 8,
  "wearers": {
    "kinds": ["citizen"],
    "sexes": ["male", "female"],
    "stages": ["adult", "elder"],
    "professions": ["colonyloom:carpenter", "colonyloom:builder"]
  }
}
```

| Field | Required | Meaning |
|---|---|---|
| `schemaVersion` | yes | always `1` |
| `model` | yes | `.bbmodel` (Blockbench project) or `.geo.json` (Bedrock geometry) |
| `texture` | no | one PNG for the whole model; without it, textures embedded in the `.bbmodel` are used |
| `skin` | no | 64×64 PNG in the classic player skin layout; replaces the body texture |
| `hide` | no | body layers not drawn: `head`, `hat`, `body`, `right_arm`, `left_arm`, `right_leg`, `left_leg` or `all` |
| `translucent` | no | `true` for semi-transparent textures (veils, glass) |
| `weight` | no | choice weight 0..10000, default 10; `0` never picks the outfit |
| `wearers` | no | filters; an empty or missing list means "any" |

## 4. Making an outfit in Blockbench

1. **Start from a shipped outfit.** Open `models/farmer_straw.bbmodel` or `models/apron_scarf.bbmodel` from the mod: the body bones with correct pivots are already there. Save a copy under a new name.
2. **Bones.** The outfit attaches to six body parts by group name (case and `_` do not matter):
   - head: `head`, `hat`, `helmet`, `hair`…;
   - body: `body`, `torso`, `chest`, `cape`, `backpack`…;
   - arms: `rightArm`/`right_arm`/`armRight`, `leftArm`/`left_arm`/`armLeft`;
   - legs: `rightLeg`/`right_leg`/`legRight`, `leftLeg`/`left_leg`/`legLeft`.

   The prefixes `biped`, `armor`, `outfit`, `clothes`, `bone` are ignored (`bipedHead` → head). A nested group belongs to the nearest recognised parent bone; anything unrecognised belongs to the body.
3. **Placement.** The model uses the vanilla player body coordinates: feet at height 0, shoulders at 24, top of the head at 32; the face looks north (−Z) like the vanilla head. Bone pivots in Bedrock `.geo.json` coordinates: head and body `0, 24, 0`, right arm `-5, 22, 0`, left arm `5, 22, 0`, right leg `-1.9, 12, 0`, left leg `1.9, 12, 0`. Do not move bone pivots: each body part rotates around its vanilla pivot.
4. **Cubes.** Inflate cubes by 0.25–0.5 so clothes do not flicker against the skin. Box UV and per-face UV (UV rotation 0/90/180/270), cube and group rotations and `mirror` all work. **Meshes** and locators are skipped — use cubes.
5. **Texture.** A `.bbmodel` keeps its texture inside the project and is picked up as is. For `.geo.json` (File → Export → Export Bedrock Geometry) put the PNG next to it and set `texture`. Transparent pixels are cut out.
6. **Hide the body.** If the outfit fully covers a body part, hide it with `hide` so skin does not poke through. Hats almost always need `"hide": ["hat"]` (the head's outer layer).
7. **Skin.** A custom 64×64 skin uses the classic layout; the left arm and leg mirror the right ones, like the vanilla zombie model.
8. **Animations** from Blockbench are not used: the outfit follows the resident's own movement (walking, arm swings, crouching, head turns).

## 5. Adding an outfit to the mod

1. Put the model, textures and definition into `colonyloom-minecraft/src/main/resources/colonyloom/outfits/`.
2. Add the definition's file name to `index.txt`.
3. Build the mod. `OutfitResourcesTest` checks that every outfit loads, its UVs stay on the texture, skins are 64×64, every kind of resident finds something to wear and no stray files are left.

Limits: model up to 48 MB, PNG up to 8 MB, up to 16 textures, 512 groups, 4096 cubes and 24576 faces, up to 256 outfits.

## 6. How it works

- `colonyloom.core.outfit` (core, no Minecraft) reads `.bbmodel` (formats 4 and 5: groups in `outliner` or in `groups`, data-URL textures) and Bedrock `.geo.json` (`minecraft:geometry` and legacy `geometry.*`) and bakes cubes into quads in the vanilla model's body-part space. The rules match vanilla `ModelPart`, and tests compare the result with vanilla geometry and the UVs of the head and arms.
- The client (`colonyloom.minecraft.outfit.client`) loads a model from the JAR the first time the outfit is seen, registers textures as dynamic textures and draws the `OutfitLayer` over the body. Each part takes the current pose of its vanilla bone (`ModelPart.translateAndRotate`), so the clothes move with the body.
- The layer is added to the base mod's `CitizenRenderer` through `EntityRenderersEvent.AddLayers` and to our `ChildRenderer`. Body layers are hidden in `RenderLivingEvent.Pre` and restored in `Post`, only for colony citizens and children.
- A broken file is logged once and the resident keeps the plain look.
