package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;

public class ExampleModClient implements ClientModInitializer {

	private static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath("lift-blocks", "keys"));

	// C toggles lift mode
	private static final KeyMapping TOGGLE_LIFT = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.lift-blocks.toggle", InputConstants.Type.KEYBOARD, InputConstants.KEY_C, CATEGORY)
	);

	// B frees the mouse to choose a target, press again to grab it back
	private static final KeyMapping AIM = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.lift-blocks.aim", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, CATEGORY)
	);

	// Left click launches the lifted blocks, but only while the mouse is free (aim mode)
	private static final KeyMapping LAUNCH = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.lift-blocks.launch", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_LEFT, CATEGORY)
	);

	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (TOGGLE_LIFT.consumeClick()) {
				sendCommand(client, "liftmode");
			}

			while (AIM.consumeClick()) {
				if (client.mouseHandler.isMouseGrabbed()) {
					// Free the mouse; the block under the crosshair becomes the target
					if (client.hitResult instanceof BlockHitResult bhr) {
						var p = bhr.getBlockPos();
						sendCommand(client, "liftaim " + p.getX() + " " + p.getY() + " " + p.getZ());
					}
					client.mouseHandler.releaseMouse();
				} else {
					// Grab the mouse again and clear the target
					client.mouseHandler.grabMouse();
					sendCommand(client, "liftclear");
				}
			}

			while (LAUNCH.consumeClick()) {
				if (!client.mouseHandler.isMouseGrabbed()) {
					sendCommand(client, "liftlaunch");
				}
			}
		});
	}

	private static void sendCommand(Minecraft client, String command) {
		if (client.player != null && client.player.connection != null) {
			client.player.connection.sendCommand(command);
		}
	}
}
