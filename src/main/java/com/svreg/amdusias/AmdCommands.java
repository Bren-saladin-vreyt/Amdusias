package com.svreg.amdusias;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * /amdusias            buka Walkman
 * /amdusias putar      putar / jeda
 * /amdusias next       lagu berikutnya
 * /amdusias prev       lagu sebelumnya
 * /amdusias stop       berhenti
 * /amdusias info       lagi muter apa
 */
public final class AmdCommands {
	private AmdCommands() {
	}

	private static void say(FabricClientCommandSource src, String msg) {
		src.sendFeedback(Component.literal("§d[Amdusias]§r " + msg));
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommandManager.literal("amdusias")
						.executes(c -> {
							WalkmanScreen.openSoon();
							return 1;
						})
						.then(ClientCommandManager.literal("putar").executes(c -> {
							MusicPlayer.togglePause();
							return 1;
						}))
						.then(ClientCommandManager.literal("next").executes(c -> {
							MusicPlayer.next();
							return 1;
						}))
						.then(ClientCommandManager.literal("prev").executes(c -> {
							MusicPlayer.prev();
							return 1;
						}))
						.then(ClientCommandManager.literal("stop").executes(c -> {
							MusicPlayer.stop();
							say(c.getSource(), "Berhenti");
							return 1;
						}))
						.then(ClientCommandManager.literal("info").executes(c -> {
							MusicPlayer.State st = MusicPlayer.state();
							if (st == MusicPlayer.State.STOPPED) {
								say(c.getSource(), "Nggak ada lagu yang diputer. Lagu di folder: " + Library.scan().size());
							} else {
								say(c.getSource(), (st == MusicPlayer.State.PAUSED ? "Dijeda: " : "Lagi muter: ")
										+ Library.title(MusicPlayer.current()) + "  (" + WalkmanScreen.time(MusicPlayer.elapsedMs()) + ")");
							}
							return 1;
						}))
		));
	}
}
