package io.github.yungplant.ape.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.yungplant.ape.mining.MiningContext;
import io.github.yungplant.ape.mining.MiningHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
	@Shadow
	protected ServerLevel level;

	@Shadow
	@Final
	protected ServerPlayer player;

	/** Face of the block the player is mining, as reported by the player action packet. */
	@Unique
	private @Nullable Direction ape$miningFace;
	@Unique
	private @Nullable BlockPos ape$miningFacePos;

	@Inject(method = "handleBlockBreakAction", at = @At("HEAD"))
	private void ape$captureMiningFace(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction direction, int maxY, int sequence,
									   CallbackInfo ci) {
		if (action != ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK) {
			this.ape$miningFace = direction;
			this.ape$miningFacePos = pos.immutable();
		}
	}

	@WrapMethod(method = "destroyBlock")
	private boolean ape$wrapDestroyBlock(BlockPos pos, Operation<Boolean> original) {
		return MiningHandler.destroyBlock((ServerPlayerGameMode) (Object) this, this.player, this.level, pos, this.ape$faceFor(pos),
			() -> original.call(pos));
	}

	@WrapOperation(
		method = "destroyBlock",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;mineBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V")
	)
	private void ape$areaDurability(ItemStack stack, Level level, BlockState state, BlockPos pos, Player owner, Operation<Void> original) {
		// Vanilla consumes durability for the block the player mined; area blocks follow the configured cost.
		if (MiningContext.shouldConsumeDurability(level.getRandom())) {
			original.call(stack, level, state, pos, owner);
		}
	}

	@Unique
	private Direction ape$faceFor(BlockPos pos) {
		if (this.ape$miningFace != null && pos.equals(this.ape$miningFacePos)) {
			return this.ape$miningFace;
		}
		// Fallback (e.g. a block broken by another mod through destroyBlock): the face the player is looking at.
		return Direction.orderedByNearest(this.player)[0].getOpposite();
	}
}
