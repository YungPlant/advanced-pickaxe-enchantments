package io.github.yungplant.ape.mining;

import io.github.yungplant.ape.config.ApeConfig;
import io.github.yungplant.ape.config.ConfigManager;
import io.github.yungplant.ape.enchantment.ModEnchantments;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;

/**
 * Tracks the block that a player is currently breaking on the server thread.
 *
 * <p>A {@link Frame} is pushed for every call of {@code ServerPlayerGameMode#destroyBlock} and popped when it
 * returns. Drops and experience emitted by vanilla code while a frame is active <em>and</em> at the frame's exact
 * position are routed through Auto Smelt / Telekinesis. Anything else (a torch popping off a neighbouring block,
 * explosions, other players) is untouched. Because the frame is keyed on one position and is popped as soon as
 * that block is done, every block's drops are processed exactly once.</p>
 */
public final class MiningContext {
	private static final ThreadLocal<ArrayDeque<Frame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);
	private static final ThreadLocal<AreaOperation> AREA = new ThreadLocal<>();

	private MiningContext() {
	}

	/**
	 * Effects that apply to one block being broken.
	 *
	 * @param smelt       Auto Smelt applies to this block's drops
	 * @param telekinesis Telekinesis applies to this block's drops
	 */
	public record Frame(ServerPlayer player, ServerLevel level, BlockPos pos, boolean smelt, boolean telekinesis) {
		public static Frame create(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack tool, boolean areaBlock) {
			ApeConfig config = ConfigManager.get();
			boolean silkTouch = ModEnchantments.level(tool, Enchantments.SILK_TOUCH) > 0;
			boolean smelt = config.autoSmelt.enabled
				&& ModEnchantments.level(tool, ModEnchantments.AUTO_SMELT) > 0
				&& !(silkTouch && config.compatibility.autoSmeltWithSilkTouch == ApeConfig.SilkTouchMode.SILK_TOUCH_PRIORITY)
				&& (!areaBlock || config.compatibility.autoSmeltAppliesToAreaBlocks);
			boolean telekinesis = config.telekinesis.enabled
				&& ModEnchantments.level(tool, ModEnchantments.TELEKINESIS) > 0
				&& (!areaBlock || config.compatibility.telekinesisAppliesToAreaBlocks);
			return new Frame(player, level, pos.immutable(), smelt, telekinesis);
		}

		public boolean hasEffects() {
			return smelt || telekinesis;
		}
	}

	/**
	 * An area operation (Vein Miner or Excavator) in progress.
	 *
	 * @param consumeDurability whether extra blocks consume durability at all
	 * @param costChance        probability that an extra block consumes durability
	 */
	public record AreaOperation(boolean consumeDurability, double costChance) {
	}

	public static void push(Frame frame) {
		FRAMES.get().push(frame);
	}

	public static void pop() {
		FRAMES.get().pop();
	}

	public static @Nullable Frame current() {
		return FRAMES.get().peek();
	}

	/** The active frame if a drop at {@code pos} belongs to the block currently being broken, otherwise null. */
	public static @Nullable Frame forDrop(Level level, BlockPos pos) {
		Frame frame = current();
		if (frame == null || frame.level() != level || !frame.pos().equals(pos)) {
			return null;
		}
		return frame;
	}

	public static boolean inAreaOperation() {
		return AREA.get() != null;
	}

	public static void beginArea(AreaOperation operation) {
		AREA.set(operation);
	}

	public static void endArea() {
		AREA.remove();
	}

	/**
	 * Whether the durability for the block being broken right now should be consumed. Always true outside of
	 * area operations (the vanilla rule for the block the player actually mined).
	 */
	public static boolean shouldConsumeDurability(RandomSource random) {
		AreaOperation operation = AREA.get();
		if (operation == null) {
			return true;
		}
		if (!operation.consumeDurability()) {
			return false;
		}
		return operation.costChance() >= 1.0 || random.nextDouble() < operation.costChance();
	}
}
