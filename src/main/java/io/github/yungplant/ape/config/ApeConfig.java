package io.github.yungplant.ape.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Plain data object serialized to {@code config/advanced_pickaxe_enchantments.json}.
 * Every value is clamped by {@link #validate()} after loading, so a hand-edited file can never
 * produce unbounded or nonsensical behaviour.
 */
public final class ApeConfig {
	/** Hard ceiling for any area operation, regardless of what the file says. */
	public static final int ABSOLUTE_MAX_BLOCKS = 256;
	public static final int ABSOLUTE_MAX_RADIUS = 16;
	public static final int ABSOLUTE_MAX_AREA = 9;

	public AutoSmelt autoSmelt = new AutoSmelt();
	public VeinMiner veinMiner = new VeinMiner();
	public Excavator excavator = new Excavator();
	public Telekinesis telekinesis = new Telekinesis();
	public Durability durability = new Durability();
	public Compatibility compatibility = new Compatibility();

	public enum Activation {
		/** The effect always triggers. */
		ALWAYS,
		/** The effect only triggers while the player is sneaking. */
		SNEAKING,
		/** The effect triggers unless the player is sneaking (sneak to mine a single block). */
		NOT_SNEAKING
	}

	public enum SilkTouchMode {
		/** Silk Touch wins: drops are not smelted when the pickaxe also has Silk Touch. */
		SILK_TOUCH_PRIORITY,
		/** Drops obtained with Silk Touch are smelted as well (e.g. Stone stays Stone, Iron Ore becomes Iron Ingot). */
		SMELT_SILK_TOUCH_DROPS
	}

	public static final class AutoSmelt {
		public boolean enabled = true;
		/** Award the furnace experience of the recipe used. */
		public boolean giveExperience = true;
		/** Multiplier applied to the furnace experience (1.0 = exactly vanilla furnace XP). */
		public double experienceMultiplier = 1.0;
		/** Item ids that must never be smelted, e.g. "minecraft:cobblestone". */
		public List<String> excludedItems = new ArrayList<>();
	}

	public static final class VeinMiner {
		public boolean enabled = true;
		public Activation activation = Activation.NOT_SNEAKING;
		/** Maximum number of blocks (including the first one) broken per activation, per level I/II/III. */
		public int[] maxBlocksPerLevel = {16, 32, 64};
		/** Maximum distance (in blocks, per axis) from the first block, per level I/II/III. */
		public int[] maxRadiusPerLevel = {4, 6, 8};
		/** Connect diagonally touching blocks too (26 neighbours instead of 6). */
		public boolean includeDiagonals = true;
		/** Treat variants of the same ore as one vein (e.g. Iron Ore and Deepslate Iron Ore). */
		public boolean matchOreVariants = true;
		/** Extra block ids that may be vein mined in addition to the #advanced_pickaxe_enchantments:vein_mineable tag. */
		public List<String> additionalBlocks = new ArrayList<>();
		/** Block ids that must never be vein mined. */
		public List<String> excludedBlocks = new ArrayList<>();
	}

	public static final class Excavator {
		public boolean enabled = true;
		public Activation activation = Activation.NOT_SNEAKING;
		/** Side length of the square area. Must be odd; 3 = 3x3. */
		public int areaSize = 3;
		/**
		 * Extra blocks may be at most this much harder than the block that was mined
		 * (stops a 3x3 of Stone from also breaking Obsidian).
		 */
		public double maxHardnessDifference = 3.0;
		/** Never break blocks that have a block entity (chests, furnaces, hoppers, signs...). */
		public boolean excludeBlockEntities = true;
		/** Block ids that must never be broken by the area (adds to the #advanced_pickaxe_enchantments:excavator_excluded tag). */
		public List<String> excludedBlocks = new ArrayList<>();
	}

	public static final class Telekinesis {
		public boolean enabled = true;
		/** Experience orbs from mined blocks (and Auto Smelt) spawn at the player instead of the block. */
		public boolean collectExperience = true;
		/** Play the item pickup sound when items are inserted. */
		public boolean playPickupSound = true;
		/** Items that do not fit are dropped at the player's feet instead of at the broken block. */
		public boolean dropOverflowAtPlayer = false;
	}

	public static final class Durability {
		/** Blocks broken by Vein Miner / Excavator (besides the first one) consume durability. */
		public boolean extraBlocksConsumeDurability = true;
		/** Chance that a block broken by Excavator I/II/III consumes durability (Unbreaking still applies afterwards). */
		public double[] excavatorCostChancePerLevel = {1.0, 0.75, 0.5};
		/** Chance that a block broken by Vein Miner I/II/III consumes durability (Unbreaking still applies afterwards). */
		public double[] veinMinerCostChancePerLevel = {1.0, 1.0, 1.0};
		/** Stop breaking extra blocks before the pickaxe breaks. */
		public boolean preventToolBreaking = true;
		/** Durability that must remain when preventToolBreaking is on. */
		public int minRemainingDurability = 1;
	}

	public static final class Compatibility {
		/** How Auto Smelt behaves on a pickaxe that also has Silk Touch. */
		public SilkTouchMode autoSmeltWithSilkTouch = SilkTouchMode.SILK_TOUCH_PRIORITY;
		/** If a pickaxe has both, Vein Miner is used on vein-mineable blocks and Excavator on everything else. When false, Excavator always wins. */
		public boolean veinMinerOverridesExcavator = true;
		/** Allow Vein Miner and Excavator on the same pickaxe. When false, only the priority one works. */
		public boolean allowVeinMinerWithExcavator = true;
		/** Apply Auto Smelt to blocks broken by Vein Miner / Excavator. */
		public boolean autoSmeltAppliesToAreaBlocks = true;
		/** Apply Telekinesis to blocks broken by Vein Miner / Excavator. */
		public boolean telekinesisAppliesToAreaBlocks = true;
	}

	/** Clamps every numeric value into a safe range and repairs missing sections. */
	public ApeConfig validate() {
		if (autoSmelt == null) autoSmelt = new AutoSmelt();
		if (veinMiner == null) veinMiner = new VeinMiner();
		if (excavator == null) excavator = new Excavator();
		if (telekinesis == null) telekinesis = new Telekinesis();
		if (durability == null) durability = new Durability();
		if (compatibility == null) compatibility = new Compatibility();

		autoSmelt.experienceMultiplier = clamp(autoSmelt.experienceMultiplier, 0.0, 10.0);
		if (autoSmelt.excludedItems == null) autoSmelt.excludedItems = new ArrayList<>();

		if (veinMiner.activation == null) veinMiner.activation = Activation.NOT_SNEAKING;
		veinMiner.maxBlocksPerLevel = fixLevels(veinMiner.maxBlocksPerLevel, new int[]{16, 32, 64}, 1, ABSOLUTE_MAX_BLOCKS);
		veinMiner.maxRadiusPerLevel = fixLevels(veinMiner.maxRadiusPerLevel, new int[]{4, 6, 8}, 1, ABSOLUTE_MAX_RADIUS);
		if (veinMiner.additionalBlocks == null) veinMiner.additionalBlocks = new ArrayList<>();
		if (veinMiner.excludedBlocks == null) veinMiner.excludedBlocks = new ArrayList<>();

		if (excavator.activation == null) excavator.activation = Activation.NOT_SNEAKING;
		excavator.areaSize = Math.clamp(excavator.areaSize, 1, ABSOLUTE_MAX_AREA);
		if (excavator.areaSize % 2 == 0) excavator.areaSize -= 1;
		excavator.maxHardnessDifference = clamp(excavator.maxHardnessDifference, 0.0, 100.0);
		if (excavator.excludedBlocks == null) excavator.excludedBlocks = new ArrayList<>();

		durability.excavatorCostChancePerLevel = fixChances(durability.excavatorCostChancePerLevel, new double[]{1.0, 0.75, 0.5});
		durability.veinMinerCostChancePerLevel = fixChances(durability.veinMinerCostChancePerLevel, new double[]{1.0, 1.0, 1.0});
		durability.minRemainingDurability = Math.clamp(durability.minRemainingDurability, 1, 1000);

		if (compatibility.autoSmeltWithSilkTouch == null) compatibility.autoSmeltWithSilkTouch = SilkTouchMode.SILK_TOUCH_PRIORITY;
		return this;
	}

	private static double clamp(double value, double min, double max) {
		if (Double.isNaN(value)) return min;
		return Math.clamp(value, min, max);
	}

	private static int[] fixLevels(int[] values, int[] defaults, int min, int max) {
		int[] result = new int[3];
		for (int i = 0; i < 3; i++) {
			int v = values != null && values.length > i ? values[i] : defaults[i];
			result[i] = Math.clamp(v, min, max);
		}
		return result;
	}

	private static double[] fixChances(double[] values, double[] defaults) {
		double[] result = new double[3];
		for (int i = 0; i < 3; i++) {
			double v = values != null && values.length > i ? values[i] : defaults[i];
			result[i] = clamp(v, 0.0, 1.0);
		}
		return result;
	}

	/** Returns the entry for an enchantment level (1-based), clamping to the available entries. */
	public static int forLevel(int[] values, int level) {
		return values[Math.clamp(level, 1, values.length) - 1];
	}

	public static double forLevel(double[] values, int level) {
		return values[Math.clamp(level, 1, values.length) - 1];
	}
}
