package com.example;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ExampleMod implements ModInitializer {
	public static final String MOD_ID = "lift-blocks";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	// Player tag that marks lift mode as enabled
	public static final String LIFT_TAG = "lift_mode";

	// Aim target chosen with B, per player
	public static final Map<UUID, BlockPos> AIM_TARGETS = new HashMap<>();

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			// /liftmode toggles the ability (C key)
			dispatcher.register(Commands.literal("liftmode").executes(ctx -> {
				ServerPlayer player = ctx.getSource().getPlayerOrException();
				if (player.getTags().contains(LIFT_TAG)) {
					player.removeTag(LIFT_TAG);
					AIM_TARGETS.remove(player.getUUID());
				} else {
					player.addTag(LIFT_TAG);
				}
				return 1;
			}));

			// /liftaim x y z sets the target (sent when B frees the mouse)
			dispatcher.register(Commands.literal("liftaim")
					.then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
						AIM_TARGETS.put(player.getUUID(), pos);
						return 1;
					})));

			// /liftclear removes the target (sent when B grabs the mouse again)
			dispatcher.register(Commands.literal("liftclear").executes(ctx -> {
				ServerPlayer player = ctx.getSource().getPlayerOrException();
				AIM_TARGETS.remove(player.getUUID());
				return 1;
			}));

			// /liftlaunch sends all lifted blocks to the aim target (left click)
			dispatcher.register(Commands.literal("liftlaunch").executes(ctx -> {
				ServerPlayer player = ctx.getSource().getPlayerOrException();
				BlockPos target = AIM_TARGETS.remove(player.getUUID());
				if (target == null || !(player.level() instanceof ServerLevel level)) return 0;
				FloatingBlocks.launch(level, player.getUUID(), target);
				return 1;
			}));
		});

		// Right-click a block while lift mode is on: the block floats up
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (!(world instanceof ServerLevel level)) return InteractionResult.PASS;
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			if (!player.getTags().contains(LIFT_TAG)) return InteractionResult.PASS;

			BlockPos pos = hit.getBlockPos();
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) return InteractionResult.PASS;

			FloatingBlocks.lift(level, pos, state, player.getUUID());
			return InteractionResult.SUCCESS;
		});

		ServerTickEvents.END_SERVER_TICK.register(this::tick);

		LOGGER.info("Lift Blocks loaded!");
	}

	private void tick(MinecraftServer server) {
		FloatingBlocks.tick(server);

		// Show the aim target with particles for players who have one
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			BlockPos target = AIM_TARGETS.get(player.getUUID());
			if (target == null || server.getTickCount() % 4 != 0) continue;
			if (player.level() instanceof ServerLevel level) {
				level.sendParticles(ParticleTypes.ENCHANT,
						target.getX() + 0.5, target.getY() + 1.1, target.getZ() + 0.5,
						5, 0.4, 0.2, 0.4, 0.02);
			}
		}
	}
}
