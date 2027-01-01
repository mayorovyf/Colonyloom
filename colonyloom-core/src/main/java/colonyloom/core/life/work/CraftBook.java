package colonyloom.core.life.work;

import colonyloom.core.life.content.Skill;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class CraftBook {
    public static final String teen_pro_YT_COALS = "#minecraft:coals";
    public static final List<String> teen_pro_YT_WOOD = List.of("#minecraft:logs_that_burn", "#minecraft:planks");
    public static final int teen_pro_YT_FIRE_BATCH = 8;
    public static final int teen_pro_YT_CRAFT_BATCH = 4;
    public static final int teen_pro_YT_LIMIT = 64;
    public static final int teen_pro_YT_FIRE_TICKS = 40;
    static final String teen_pro_YT_ID = "#?[a-z0-9_.-]+:[a-z0-9_./-]+";
    public static final List<String> teen_pro_YT_COLORS = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    public record Part(String id, int count, int chance) {
        public Part {
            Objects.requireNonNull(id, "id");
            if (!id.matches(teen_pro_YT_ID)) throw new IllegalArgumentException("Invalid item id " + id);
            if (count < 1 || count > 64) throw new IllegalArgumentException("Invalid count " + count + " of " + id);
            if (chance < 1 || chance > 100) throw new IllegalArgumentException("Invalid chance " + chance + " of " + id);
        }

        public boolean tag() { return id.startsWith("#"); }
    }

    public record Recipe(List<Part> inputs, List<Part> outputs, boolean fire, boolean local, int ticks, int limit) {
        public Recipe {
            inputs = List.copyOf(inputs);
            outputs = List.copyOf(outputs);
            if (inputs.isEmpty() || outputs.isEmpty()) throw new IllegalArgumentException("A recipe needs inputs and outputs");
            if (ticks < 10 || ticks > 2_400) throw new IllegalArgumentException("Invalid recipe time " + ticks);
            if (limit < 1 || limit > 256) throw new IllegalArgumentException("Invalid stock limit " + limit);
            if (fire && (inputs.size() != 1 || inputs.getFirst().count() != 1 || outputs.size() != 1 || outputs.getFirst().count() != 1))
                throw new IllegalArgumentException("A furnace turns one item into one item");
            Set<String> seen = new LinkedHashSet<>();
            for (Part input : inputs) if (!seen.add(input.id())) throw new IllegalArgumentException("Repeated input " + input.id());
            for (Part output : outputs) {
                if (output.tag()) throw new IllegalArgumentException("Outputs are items, not tags: " + output.id());
                if (seen.contains(output.id())) throw new IllegalArgumentException("A recipe gives back its own input " + output.id());
            }
        }

        public Part main() { return outputs.getFirst(); }
    }

    public record Workshop(String building, Skill skill, List<Recipe> recipes) {
        public Workshop {
            Objects.requireNonNull(building, "building");
            Objects.requireNonNull(skill, "skill");
            recipes = List.copyOf(recipes);
            if (recipes.isEmpty()) throw new IllegalArgumentException("A workshop needs recipes: " + building);
        }

        public Set<String> products() {
            Set<String> products = new LinkedHashSet<>();
            for (Recipe recipe : recipes) for (Part output : recipe.outputs()) products.add(output.id());
            return products;
        }

        public Set<String> materials() {
            Set<String> materials = new LinkedHashSet<>();
            for (Recipe recipe : recipes) for (Part input : recipe.inputs()) materials.add(input.id());
            return materials;
        }

        public Set<String> goods() {
            Set<String> goods = products();
            goods.removeAll(materials());
            return goods;
        }

        public Set<String> keys() {
            Set<String> keys = new LinkedHashSet<>(materials());
            keys.addAll(products());
            for (Recipe recipe : recipes) {
                if (!recipe.fire()) continue;
                keys.add(teen_pro_YT_COALS);
                keys.addAll(teen_pro_YT_WOOD);
                break;
            }
            return keys;
        }
    }

    private static final Map<String, Workshop> teen_pro_YT_BOOK = book();

    private CraftBook() {}

    public static Workshop workshop(String building) { return teen_pro_YT_BOOK.get(building); }

    public static Set<String> buildings() { return Collections.unmodifiableSet(teen_pro_YT_BOOK.keySet()); }

    static List<Part> parts(String text) {
        List<Part> parts = new ArrayList<>();
        for (String piece : text.split(",")) {
            String[] words = piece.trim().split(" +");
            int at = 0, count = 1, chance = 100;
            if (words[0].matches("[0-9]+")) {
                count = Integer.parseInt(words[0]);
                at = 1;
            }
            if (at >= words.length) throw new IllegalArgumentException("Missing item in " + text);
            String id = words[at];
            if (words.length > at + 1) {
                String last = words[at + 1];
                if (!last.matches("[0-9]+%") || words.length > at + 2) throw new IllegalArgumentException("Bad part " + piece);
                chance = Integer.parseInt(last.substring(0, last.length() - 1));
            }
            parts.add(new Part(qualify(id), count, chance));
        }
        return parts;
    }

    static String qualify(String id) {
        boolean tag = id.startsWith("#");
        String bare = tag ? id.substring(1) : id;
        if (bare.indexOf(':') < 0) bare = "minecraft:" + bare;
        return tag ? "#" + bare : bare;
    }

    private static final class Sheet {
        private final String teen_pro_YT_building;
        private final Skill teen_pro_YT_skill;
        private final List<Recipe> teen_pro_YT_recipes = new ArrayList<>();

        Sheet(String building, Skill skill) {
            teen_pro_YT_building = building;
            teen_pro_YT_skill = skill;
        }

        Sheet craft(int ticks, String inputs, String outputs) { return add(ticks, inputs, outputs, false, false, teen_pro_YT_LIMIT); }

        Sheet craft(int ticks, String inputs, String outputs, int limit) { return add(ticks, inputs, outputs, false, false, limit); }

        Sheet own(int ticks, String inputs, String outputs) { return add(ticks, inputs, outputs, false, true, teen_pro_YT_LIMIT); }

        Sheet fire(String input, String output) { return add(teen_pro_YT_FIRE_TICKS, input, output, true, false, teen_pro_YT_LIMIT); }

        private Sheet add(int ticks, String inputs, String outputs, boolean fire, boolean local, int limit) {
            teen_pro_YT_recipes.add(new Recipe(parts(inputs), parts(outputs), fire, local, ticks, limit));
            return this;
        }

        Workshop done() { return new Workshop(teen_pro_YT_building, teen_pro_YT_skill, teen_pro_YT_recipes); }
    }

    private static Map<String, Workshop> book() {
        List<Sheet> sheets = new ArrayList<>();
        sheets.add(new Sheet("alchemist",Skill.MEDICINE)
                .craft(100,"blaze_rod","2 blaze_powder",16)
                .craft(100,"slime_ball, blaze_powder","magma_cream",16)
                .craft(80,"spider_eye, brown_mushroom, sugar","fermented_spider_eye",16)
                .craft(120,"8 gold_nugget, carrot","golden_carrot",16)
                .craft(120,"8 gold_ingot, apple","golden_apple",4));
        sheets.add(new Sheet("enchanter",Skill.ARTS)
                .craft(80,"3 sugar_cane","3 paper")
                .craft(100,"3 paper, leather","book",32)
                .craft(120,"book, ink_sac, feather","writable_book",4)
                .craft(160,"6 #planks, 3 book","bookshelf",12));
        sheets.add(new Sheet("baker", Skill.CRAFTING)
                .craft(80, "3 wheat", "bread")
                .craft(100, "2 wheat, cocoa_beans", "8 cookie")
                .craft(100, "pumpkin, sugar, egg", "pumpkin_pie")
                .craft(160, "3 wheat, 2 sugar, egg, 3 milk_bucket", "cake, 3 bucket", 4)
                .craft(40, "sugar_cane", "sugar"));
        sheets.add(new Sheet("cook", Skill.CRAFTING)
                .fire("beef", "cooked_beef").fire("porkchop", "cooked_porkchop").fire("chicken", "cooked_chicken")
                .fire("mutton", "cooked_mutton").fire("rabbit", "cooked_rabbit").fire("cod", "cooked_cod")
                .fire("salmon", "cooked_salmon").fire("potato", "baked_potato").fire("kelp", "dried_kelp"));
        sheets.add(new Sheet("kitchen", Skill.CRAFTING)
                .craft(80, "red_mushroom, brown_mushroom, bowl", "mushroom_stew", 8)
                .craft(80, "6 beetroot, bowl", "beetroot_soup", 8)
                .craft(120, "cooked_rabbit, carrot, baked_potato, brown_mushroom, bowl", "rabbit_stew", 8)
                .craft(80, "8 gold_nugget, carrot", "golden_carrot")
                .craft(60, "3 #planks", "4 bowl", 16));
        sheets.add(new Sheet("smeltery", Skill.CRAFTING)
                .fire("raw_iron", "iron_ingot").fire("raw_gold", "gold_ingot").fire("raw_copper", "copper_ingot")
                .fire("iron_ore", "iron_ingot").fire("deepslate_iron_ore", "iron_ingot")
                .fire("gold_ore", "gold_ingot").fire("deepslate_gold_ore", "gold_ingot").fire("nether_gold_ore", "gold_ingot")
                .fire("copper_ore", "copper_ingot").fire("deepslate_copper_ore", "copper_ingot")
                .fire("#logs_that_burn", "charcoal")
                .craft(60, "9 iron_nugget", "iron_ingot")
                .craft(60, "9 gold_nugget", "gold_ingot"));
        sheets.add(new Sheet("stone_smeltery", Skill.CRAFTING)
                .fire("cobblestone", "stone").fire("clay_ball", "brick").fire("netherrack", "nether_brick").fire("clay", "terracotta")
                .fire("cobbled_deepslate", "deepslate").fire("sandstone", "smooth_sandstone").fire("red_sandstone", "smooth_red_sandstone")
                .craft(60, "4 brick", "bricks")
                .craft(60, "4 nether_brick", "nether_bricks"));
        sheets.add(new Sheet("glassblower", Skill.CRAFTING)
                .fire("sand", "glass").fire("red_sand", "glass")
                .craft(80, "6 glass", "16 glass_pane")
                .craft(60, "3 glass", "3 glass_bottle")
                .craft(80, "4 amethyst_shard, glass", "2 tinted_glass"));
        sheets.add(new Sheet("crusher", Skill.CRAFTING)
                .craft(60, "cobblestone", "gravel")
                .craft(60, "gravel", "sand")
                .craft(40, "bone", "3 bone_meal"));
        sheets.add(new Sheet("sifter", Skill.CRAFTING)
                .craft(80, "gravel", "flint 50%, iron_nugget 10%, gold_nugget 4%")
                .craft(80, "dirt", "wheat_seeds 25%, beetroot_seeds 10%, pumpkin_seeds 6%, melon_seeds 6%, potato 4%, carrot 4%")
                .craft(80, "sand", "clay_ball 25%, gold_nugget 5%")
                .craft(80, "soul_sand", "quartz 20%, nether_wart 8%, glowstone_dust 8%"));
        sheets.add(new Sheet("stonemason", Skill.CRAFTING)
                .craft(80, "4 stone", "4 stone_bricks")
                .craft(60, "3 stone", "6 stone_slab")
                .craft(80, "6 stone_bricks", "4 stone_brick_stairs")
                .craft(80, "6 cobblestone", "6 cobblestone_wall")
                .craft(60, "stone_bricks", "chiseled_stone_bricks")
                .craft(60, "stone_bricks, vine", "mossy_stone_bricks")
                .craft(60, "cobblestone, vine", "mossy_cobblestone")
                .craft(80, "4 granite", "4 polished_granite")
                .craft(80, "4 diorite", "4 polished_diorite")
                .craft(80, "4 andesite", "4 polished_andesite")
                .craft(80,"4 cobbled_deepslate","4 polished_deepslate")
                .craft(80,"4 polished_deepslate","4 deepslate_bricks")
                .craft(80,"4 blackstone","4 polished_blackstone")
                .craft(80,"4 polished_blackstone","4 polished_blackstone_bricks"));
        sheets.add(new Sheet("dyer", Skill.ARTS)
                .craft(40, "dandelion", "yellow_dye").craft(40, "poppy", "red_dye").craft(40, "cornflower", "blue_dye")
                .craft(40, "blue_orchid", "light_blue_dye").craft(40, "allium", "magenta_dye").craft(40, "azure_bluet", "light_gray_dye")
                .craft(40, "red_tulip", "red_dye").craft(40, "orange_tulip", "orange_dye").craft(40, "white_tulip", "light_gray_dye")
                .craft(40, "pink_tulip", "pink_dye").craft(40, "oxeye_daisy", "light_gray_dye").craft(40, "lily_of_the_valley", "white_dye")
                .craft(40, "wither_rose", "black_dye").craft(40, "torchflower", "orange_dye").craft(40, "pink_petals", "pink_dye")
                .craft(40, "sunflower", "2 yellow_dye").craft(40, "lilac", "2 magenta_dye").craft(40, "rose_bush", "2 red_dye")
                .craft(40, "peony", "2 pink_dye").craft(40, "pitcher_plant", "2 cyan_dye")
                .craft(40, "bone_meal", "white_dye").craft(40, "lapis_lazuli", "blue_dye").craft(40, "cocoa_beans", "brown_dye")
                .craft(40, "ink_sac", "black_dye").craft(40, "beetroot", "red_dye")
                .fire("cactus", "green_dye").fire("sea_pickle", "lime_dye")
                .craft(40, "yellow_dye, red_dye", "2 orange_dye").craft(40, "blue_dye, white_dye", "2 light_blue_dye")
                .craft(40, "red_dye, white_dye", "2 pink_dye").craft(40, "green_dye, white_dye", "2 lime_dye")
                .craft(40, "blue_dye, green_dye", "2 cyan_dye").craft(40, "blue_dye, red_dye", "2 purple_dye")
                .craft(40, "purple_dye, pink_dye", "2 magenta_dye").craft(40, "black_dye, white_dye", "2 gray_dye")
                .craft(40, "gray_dye, white_dye", "2 light_gray_dye"));
        sheets.add(new Sheet("fletcher", Skill.CRAFTING)
                .craft(80, "flint, stick, feather", "4 arrow")
                .craft(100, "3 stick, 3 string", "bow", 4)
                .craft(100, "3 stick, 2 string", "fishing_rod", 4)
                .craft(40, "2 #planks", "4 stick")
                .craft(80, "4 glowstone_dust, arrow", "2 spectral_arrow"));
        sheets.add(new Sheet("composter", Skill.FARMING)
                .craft(60, "8 #leaves", "bone_meal")
                .own(60, "8 #saplings", "bone_meal")
                .own(60, "8 wheat_seeds", "bone_meal")
                .own(60, "8 beetroot_seeds", "bone_meal")
                .own(60, "8 short_grass", "bone_meal")
                .craft(60, "4 rotten_flesh", "bone_meal")
                .craft(40, "bone", "3 bone_meal"));
        Sheet mixer = new Sheet("concrete_mixer", Skill.CRAFTING);
        for (String color : teen_pro_YT_COLORS) mixer.craft(60, color + "_dye, 4 sand, 4 gravel", "8 " + color + "_concrete_powder", 32);
        for (String color : teen_pro_YT_COLORS) mixer.craft(80, "8 " + color + "_concrete_powder", "8 " + color + "_concrete");
        sheets.add(mixer);
        sheets.add(new Sheet("blacksmith", Skill.CRAFTING)
                .craft(120, "2 iron_ingot", "shears", 2)
                .craft(120, "3 iron_ingot", "bucket", 4)
                .craft(160, "2 iron_ingot, 2 stick", "iron_hoe", 2)
                .craft(160, "3 iron_ingot, 2 stick", "iron_axe", 2)
                .craft(160, "3 iron_ingot, 2 stick", "iron_pickaxe", 2)
                .craft(160, "iron_ingot, 2 stick", "iron_shovel", 2)
                .craft(160, "2 iron_ingot, stick", "iron_sword", 2)
                .craft(200, "5 iron_ingot", "iron_helmet", 1)
                .craft(240, "8 iron_ingot", "iron_chestplate", 1)
                .craft(220, "7 iron_ingot", "iron_leggings", 1)
                .craft(180, "4 iron_ingot", "iron_boots", 1)
                .craft(80,"2 #planks","4 stick",12)
                .craft(80,"2 #planks, 2 stick","wooden_hoe",2)
                .craft(80,"3 #planks, 2 stick","wooden_axe",2)
                .craft(80,"3 #planks, 2 stick","wooden_pickaxe",2)
                .craft(80,"#planks, 2 stick","wooden_shovel",2)
                .craft(80,"2 #planks, stick","wooden_sword",2)
                .craft(110,"2 cobblestone, 2 stick","stone_hoe",2)
                .craft(110,"3 cobblestone, 2 stick","stone_axe",2)
                .craft(110,"3 cobblestone, 2 stick","stone_pickaxe",2)
                .craft(110,"cobblestone, 2 stick","stone_shovel",2)
                .craft(110,"2 cobblestone, stick","stone_sword",2));
        sheets.add(new Sheet("mechanic", Skill.CRAFTING)
                .craft(120, "6 iron_ingot, stick", "16 rail")
                .craft(80, "8 iron_nugget, torch", "lantern", 16)
                .craft(80, "2 iron_nugget, iron_ingot", "chain", 16)
                .craft(100, "6 iron_ingot", "16 iron_bars")
                .craft(160, "5 iron_ingot, chest", "hopper", 4)
                .craft(160, "3 #planks, 4 cobblestone, iron_ingot, redstone", "piston", 4)
                .craft(40, "cobblestone, stick", "lever", 16)
                .craft(40, "redstone, stick", "redstone_torch", 16)
                .craft(80,"8 #planks","chest",8)
                .craft(60,"4 #planks","crafting_table",4)
                .craft(80,"8 cobblestone","furnace",4)
                .craft(50,"#coals, stick","4 torch",32)
                .craft(60,"3 oak_planks","6 oak_slab",36)
                .craft(70,"6 oak_planks","4 oak_stairs",32)
                .craft(80,"4 oak_planks, 2 stick","3 oak_fence",24)
                .craft(80,"2 oak_planks, 4 stick","oak_fence_gate",4)
                .craft(80,"3 white_wool, 3 #planks","white_bed",3));
        Sheet smith=sheets.stream().filter(s->s.teen_pro_YT_building.equals("blacksmith")).findFirst().orElseThrow();
        for (String material:List.of("leather","golden","diamond")) {
            String input=material.equals("golden")?"gold_ingot":material;
            smith.craft(160,"5 "+input,material+"_helmet",1)
                    .craft(200,"8 "+input,material+"_chestplate",1)
                    .craft(190,"7 "+input,material+"_leggings",1)
                    .craft(140,"4 "+input,material+"_boots",1);
        }
        smith.craft(220,"2 diamond, 2 stick","diamond_hoe",1)
                .craft(220,"3 diamond, 2 stick","diamond_axe",1)
                .craft(220,"3 diamond, 2 stick","diamond_pickaxe",1)
                .craft(220,"diamond, 2 stick","diamond_shovel",1)
                .craft(220,"2 diamond, stick","diamond_sword",1)
                .craft(80,"iron_ingot","9 iron_nugget",18)
                .craft(80,"gold_ingot","9 gold_nugget",18);
        Sheet carpenter=new Sheet("carpenter_hut",Skill.CRAFTING);
        for (String type:List.of("oak","spruce","birch","jungle","acacia","dark_oak","mangrove","cherry","crimson","warped")) {
            String planks=type+"_planks";
            String log=type+(type.equals("crimson") || type.equals("warped")?"_stem":"_log");
            carpenter.craft(60,log,"4 "+planks,32)
                    .craft(60,"3 "+planks,"6 "+type+"_slab",18)
                    .craft(70,"6 "+planks,"4 "+type+"_stairs",16)
                    .craft(70,"4 "+planks+", 2 stick","3 "+type+"_fence",12)
                    .craft(70,"2 "+planks+", 4 stick",type+"_fence_gate",4);
        }
        carpenter.craft(40,"2 #planks","4 stick",24)
                .craft(60,"8 #planks","chest",6)
                .craft(60,"4 #planks","crafting_table",4)
                .craft(60,"7 stick","3 ladder",12)
                .craft(80,"3 white_wool, 3 #planks","white_bed",3);
        sheets.add(carpenter);
        sheets.add(new Sheet("laboratory",Skill.MEDICINE)
                .craft(80,"sugar_cane","sugar",16)
                .craft(90,"3 sugar_cane","3 paper",24)
                .craft(120,"4 glass_bottle, honey_block","4 honey_bottle",8));
        Map<String, Workshop> book = new LinkedHashMap<>();
        for (Sheet sheet : sheets) {
            Workshop workshop = sheet.done();
            if (book.put(workshop.building(), workshop) != null) throw new IllegalStateException("Workshop listed twice: " + workshop.building());
        }
        return Collections.unmodifiableMap(book);
    }
}
