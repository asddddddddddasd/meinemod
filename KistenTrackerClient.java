package io.github.kistentracker;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;

/**
 * Zaehlt Warzone-Kisten auf RandyMC.
 *
 * Eine Warzone-Kiste verschwindet, sobald man sie schliesst. Gezaehlt wird deshalb erst, wenn
 * 1. eine Kiste angeklickt wurde, 2. sich ihr Menue geoeffnet hat und
 * 3. der Block nach dem Schliessen weg ist. Kisten auf dem Plot bleiben stehen und zaehlen nicht.
 */
public final class KistenTrackerClient implements ClientModInitializer {
	/** So lange darf es vom Klick bis zum Oeffnen des Menues dauern (3 s). */
	private static final int OPEN_TIMEOUT = 60;
	/** So lange wird nach dem Schliessen geprueft, ob die Kiste verschwindet (5 s). */
	private static final int VANISH_TIMEOUT = 100;
	private static final int MAX_DISTANCE = 48;

	private static final class OpenedChest {
		final Level level;
		final BlockPos pos;
		final boolean booster;
		Screen screen;
		int ticks;

		OpenedChest(Level level, BlockPos pos, boolean booster) {
			this.level = level;
			this.pos = pos;
			this.booster = booster;
		}
	}

	private final TrackerData data = TrackerData.load();
	private final List<OpenedChest> closed = new ArrayList<>();
	private OpenedChest current;
	private int session;

	@Override
	public void onInitializeClient() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && onRandyMc()) {
				clicked(level, hit.getBlockPos().immutable());
			}
			return InteractionResult.PASS; // Nur beobachten, nie eingreifen.
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath("kistentracker", "counter"), this::drawHud);
		registerCommands();
	}

	private static boolean onRandyMc() {
		ServerData server = Minecraft.getInstance().getCurrentServer();
		if (server == null || server.ip == null) {
			return false;
		}
		String host = server.ip.trim().toLowerCase(Locale.ROOT);
		int port = host.indexOf(':');
		if (port >= 0) {
			host = host.substring(0, port);
		}
		if (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		return host.equals("randymc.de") || host.endsWith(".randymc.de");
	}

	private static boolean isChest(Block block) {
		return block instanceof ChestBlock || block instanceof EnderChestBlock;
	}

	private void clicked(Level level, BlockPos pos) {
		Block block = level.getBlockState(pos).getBlock();
		if (!isChest(block)) {
			return;
		}
		if (data.world != null && !data.world.equals(level.dimension().toString())) {
			return;
		}
		closed.removeIf(chest -> chest.level == level && chest.pos.equals(pos));
		current = new OpenedChest(level, pos, block instanceof EnderChestBlock);
	}

	private void tick(Minecraft client) {
		if (client.level == null || client.player == null) {
			current = null;
			closed.clear();
			return;
		}

		if (current != null) {
			Screen screen = client.gui.screen();
			if (current.level != client.level) {
				current = null;
			} else if (current.screen == null) {
				if (screen instanceof ContainerScreen) {
					current.screen = screen;
				} else if (++current.ticks > OPEN_TIMEOUT) {
					current = null;
				}
			} else if (screen != current.screen) {
				current.ticks = 0;
				closed.add(current);
				current = null;
			}
		}

		Iterator<OpenedChest> iterator = closed.iterator();
		while (iterator.hasNext()) {
			OpenedChest chest = iterator.next();
			// Nach einem Teleport ist der Chunk weg; das darf nicht als verschwundene Kiste gelten.
			if (chest.level != client.level || !chest.level.isLoaded(chest.pos)
					|| client.player.blockPosition().distManhattan(chest.pos) > MAX_DISTANCE) {
				iterator.remove();
			} else if (!isChest(chest.level.getBlockState(chest.pos).getBlock())) {
				iterator.remove();
				session++;
				data.add(chest.booster);
			} else if (++chest.ticks > VANISH_TIMEOUT) {
				iterator.remove();
			}
		}
	}

	private void drawHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		if (!data.hud || !onRandyMc()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		String[] lines = {
				"Warzone-Kisten",
				"Gesamt: " + data.total(),
				"Heute: " + data.today(),
				"Sitzung: " + session
		};
		int width = 0;
		for (String line : lines) {
			width = Math.max(width, client.font.width(line));
		}
		int boxWidth = width + 8;
		int boxHeight = lines.length * 10 + 6;
		int x = Math.max(0, Math.min(data.x, graphics.guiWidth() - boxWidth));
		int y = Math.max(0, Math.min(data.y, graphics.guiHeight() - boxHeight));
		graphics.fill(x, y, x + boxWidth, y + boxHeight, 0x90000000);
		for (int i = 0; i < lines.length; i++) {
			graphics.text(client.font, lines[i], x + 4, y + 4 + i * 10, i == 0 ? 0xFFFFAA00 : 0xFFFFFFFF, true);
		}
	}

	private static int reply(FabricClientCommandSource source, String text) {
		source.sendFeedback(Component.literal("[Kisten-Tracker] " + text));
		return 1;
	}

	private void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
				ClientCommands.literal("kistentracker")
						.executes(c -> reply(c.getSource(), "Gesamt: " + data.total()
								+ " (normal: " + data.normal + ", Booster: " + data.booster + "), heute: "
								+ data.today() + ", Sitzung: " + session))
						.then(ClientCommands.literal("hud").executes(c -> {
							data.hud = !data.hud;
							data.save();
							return reply(c.getSource(), data.hud ? "Anzeige an." : "Anzeige aus.");
						}))
						.then(ClientCommands.literal("position")
								.then(ClientCommands.argument("x", IntegerArgumentType.integer(0))
										.then(ClientCommands.argument("y", IntegerArgumentType.integer(0)).executes(c -> {
											data.x = IntegerArgumentType.getInteger(c, "x");
											data.y = IntegerArgumentType.getInteger(c, "y");
											data.save();
											return reply(c.getSource(), "Anzeige verschoben.");
										}))))
						.then(ClientCommands.literal("welt")
								.then(ClientCommands.literal("nur-diese").executes(c -> {
									data.world = c.getSource().getLevel().dimension().toString();
									data.save();
									return reply(c.getSource(), "Es zaehlen nur noch Kisten in dieser Welt.");
								}))
								.then(ClientCommands.literal("alle").executes(c -> {
									data.world = null;
									data.save();
									return reply(c.getSource(), "Es zaehlen Kisten in allen Welten.");
								})))
						.then(ClientCommands.literal("reset")
								.executes(c -> reply(c.getSource(), "Zum Loeschen: /kistentracker reset bestaetigen"))
								.then(ClientCommands.literal("bestaetigen").executes(c -> {
									session = 0;
									data.reset();
									return reply(c.getSource(), "Zaehler zurueckgesetzt.");
								})))));
	}
}
