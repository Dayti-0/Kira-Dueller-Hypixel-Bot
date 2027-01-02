package net.minecraft.init;

import net.minecraft.item.*;

public class Items {
    public static final Item diamond_sword = new ItemSword().named("swordDiamond").usedFor(72000).stacked(1);
    public static final Item iron_sword = new ItemSword().named("swordIron").usedFor(72000).stacked(1);
    public static final Item fishing_rod = new ItemFishingRod().named("fishingRod").stacked(1);
    public static final Item bow = new ItemBow().named("bow").usedFor(72000).stacked(1);
    public static final Item arrow = new Item().named("arrow");
    public static final Item golden_apple = new ItemAppleGold().named("appleGold").usedFor(32);
    public static final Item skull = new ItemSkull().named("skull.char");
    public static final Item bucket = new ItemBucket().named("bucket").stacked(16);
    public static final Item water_bucket = new ItemBucket().named("bucketWater").stacked(1);
    public static final Item lava_bucket = new ItemBucket().named("bucketLava").stacked(1);
    public static final Item diamond_axe = new ItemAxe().named("hatchetDiamond").stacked(1);
    public static final Item diamond_pickaxe = new ItemPickaxe().named("pickaxeDiamond").stacked(1);
    public static final Item potionitem = new ItemPotion().named("potion").usedFor(32).stacked(1);
    public static final Item milk_bucket = new ItemBucketMilk().named("milk").usedFor(32).stacked(1);
    public static final Item spawn_egg = new ItemMonsterPlacer().named("monsterPlacer");
    public static final Item snowball = new ItemSnowball().named("snowball").stacked(16);
    public static final Item egg = new ItemEgg().named("egg").stacked(16);
    public static final Item ender_pearl = new ItemEnderPearl().named("enderPearl").stacked(16);
    public static final Item cooked_beef = new ItemFood().healing(8).named("beefCooked").usedFor(32);
    public static final Item diamond_helmet = new ItemArmor().named("helmetDiamond"), diamond_chestplate = new ItemArmor().named("chestplateDiamond"),
        diamond_leggings = new ItemArmor().named("leggingsDiamond"), diamond_boots = new ItemArmor().named("bootsDiamond");
    public static final Item flint_and_steel = new Item().named("flintAndSteel").stacked(1);
    public static final Item rotten_flesh = new ItemFood().named("rottenFlesh").usedFor(32), glass_bottle = new Item().named("glassBottle");
    public static final Item stone_sword = new ItemSword().named("swordStone").usedFor(72000).stacked(1), golden_sword = new ItemSword().named("swordGold").usedFor(72000).stacked(1);
    public static final Item stone_axe = new ItemAxe().named("hatchetStone").stacked(1), iron_axe = new ItemAxe().named("hatchetIron").stacked(1);
    public static final Item diamond_hoe = new ItemHoe().named("hoeDiamond").stacked(1), ghast_tear = new Item().named("ghastTear"), stick = new Item().named("stick"), fire_charge = new Item().named("fireball");
    public static final Item saddle = new Item().named("saddle").stacked(1), wheat = new Item().named("wheat");
    public static final Item paper = new Item().named("paper");
    public static final Item fish = new ItemFood().named("fish").usedFor(32);
    public static final Item cooked_fish = new ItemFood().named("cookedFish").usedFor(32);
}
