package com.example;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class FloatingBlocks {

	private static final double LIFT_HEIGHT = 3.0;
	private static final int LIFT_TICKS = 40;
	private static final int FLIGHT_TICKS = 30;
	private static final double ARC_HEIGHT = 4.0;
	private static final int CRATER_RADIUS = 3;

	private static class Floating {
		final Display.BlockDisplay display;
		final UUID owner;
		final double x, z;
		double y;
		double startY;
		int age = 0;

		boolean launched = false;
		double fromX, fromY, fromZ;
		double toX, toY, toZ;
		int flightAge = 0;

		Floating(Display.BlockDisplay display, UUID owner, double x, double y, double z) {
			this.display = display;
			this.owner = owner;
			this.x = x;
			this.y = y;
			this.startY = y;
			this.z = z;
		}
	}

	private static final List<Floating> ACTIVE = new ArrayList<>();

	// Turns a real block into a floating display entity
	public static void lift(ServerLevel level, BlockPos pos, BlockState state, UUID owner) {
		Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
		display.setBlockState(state);
		display.setPos(pos.getX(), pos.getY(), pos.getZ());
		level.addFreshEntity(display);
		level.removeBlock(pos, false);
		ACTIVE.add(new Floating(display, owner, pos.getX(), pos.getY(), pos.getZ()));
	}

	// Sends every hovering block of this player toward the target
	public static int launch(ServerLevel level, UUID owner, BlockPos target) {
		int count = 0;
		for (Floating f : ACTIVE) {
			if (f.launched || !f.owner.equals(owner) || f.display.isRemoved()) continue;
			f.launched = true;
			f.fromX = f.x;
			f.fromY = f.y;
			f.fromZ = f.z;
			f.toX = target.getX() + 0.5;
			f.toY = target.getY() + 1.0;
			f.toZ = target.getZ() + 0.5;
			count++;
		}
		return count;
	}

	// Runs every server tick
	public static void tick(MinecraftServer server) {
		Iterator<Floating> it = ACTIVE.iterator();
		while (it.hasNext()) {
			Floating f = it.next();
			if (f.display.isRemoved()) {
				it.remove();
				continue;
			}

			if (!f.launched) {
				hover(f);
				continue;
			}

			// Flying toward the target along an arc
			f.flightAge++;
			double t = Math.min(f.flightAge / (double) FLIGHT_TICKS, 1.0);
			double x = lerp(f.fromX, f.toX, t);
			double z = lerp(f.fromZ, f.toZ, t);
			double y = lerp(f.fromY, f.toY, t) + Math.sin(Math.PI * t) * ARC_HEIGHT;
			f.display.setPos(x, y, z);

			if (f.display.level() instanceof ServerLevel sl && f.flightAge % 2 == 0) {
				sl.sendParticles(ParticleTypes.CLOUD, x + 0.5, y + 0.5, z + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
			}

			if (t >= 1.0) {
				if (f.display.level() instanceof ServerLevel sl) {
					impact(sl, new BlockPos((int) Math.floor(f.toX), (int) Math.floor(f.toY) - 1, (int) Math.floor(f.toZ)));
				}
				f.display.discard();
				it.remove();
			}
		}
	}

	private static void hover(Floating f) {
		f.age++;
		double progress = Math.min(f.age / (double) LIFT_TICKS, 1.0);
		double ease = 1.0 - Math.pow(1.0 - progress, 3);
		f.y = f.startY + LIFT_HEIGHT * ease + Math.sin(f.age / 20.0) * 0.15;
		f.display.setPos(f.x, f.y, f.z);

		if (f.age % 5 == 0 && f.display.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.END_ROD, f.x + 0.5, f.y + 0.5, f.z + 0.5, 3, 0.3, 0.3, 0.3, 0.01);
		}
	}

	// Digs a crater in a sphere around the impact point
	private static void impact(ServerLevel level, BlockPos center) {
		int r = CRATER_RADIUS;
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					if (dx * dx + dy * dy + dz * dz > r * r) continue;
					BlockPos p = center.offset(dx, dy, dz);
					BlockState s = level.getBlockState(p);
					if (s.isAir() || s.getDestroySpeed(level, p) < 0) continue; // skip unbreakable blocks
					level.removeBlock(p, false);
				}
			}
		}

		level.sendParticles(ParticleTypes.EXPLOSION,
				center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
				3, 1.0, 1.0, 1.0, 0.0);
		level.playSound(null, center, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 2.0f, 1.0f);
	}

	private static double lerp(double a, double b, double t) {
		return a + (b - a) * t;
	}
}
