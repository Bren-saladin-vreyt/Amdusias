package com.svreg.amdusias;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.network.chat.Component;

/**
 * /amdusias            buka Walkman
 * /amdusias putar      putar / jeda
 * /amdusias next       lagu berikutnya
 * /amdusias prev       lagu sebelumnya
 * /amdusias stop       berhenti
 * /amdusias info       lagi muter apa
 * /amdusias ke 1:30    lompat ke menit 1 detik 30 (bisa juga "90" = detik ke-90,
 *                      "+10" = maju 10 detik, "-10" = mundur 10 detik)
 */
public final class AmdCommands {
	private AmdCommands() {
	}

	private static void say(FabricClientCommandSource src, String msg) {
		src.sendFeedback(Component.literal("§d[Amdusias]§r " + msg));
	}

	/** "1:30" -> 90000, "90" -> 90000, "1:02:03" -> 3723000. -1 kalau formatnya salah */
	static long parseTime(String s) {
		try {
			String[] parts = s.trim().split(":");
			if (parts.length == 0 || parts.length > 3) {
				return -1;
			}
			long sec = 0;
			for (String part : parts) {
				sec = sec * 60 + Long.parseLong(part.trim());
			}
			return sec * 1000;
		} catch (NumberFormatException e) {
			return -1;
		}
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
						.then(ClientCommandManager.literal("ke")
								.then(ClientCommandManager.argument("waktu", StringArgumentType.greedyString()).executes(c -> {
									String arg = StringArgumentType.getString(c, "waktu").trim();
									if (MusicPlayer.state() == MusicPlayer.State.STOPPED) {
										say(c.getSource(), "Putar lagu dulu");
										return 0;
									}
									boolean rel = arg.startsWith("+") || arg.startsWith("-");
									long ms = parseTime(rel ? arg.substring(1) : arg);
									if (ms < 0) {
										say(c.getSource(), "Format waktu salah. Contoh: /amdusias ke 1:30, ke 90, ke +10, ke -10");
										return 0;
									}
									long target = rel ? MusicPlayer.elapsedMs() + (arg.startsWith("-") ? -ms : ms) : ms;
									target = Math.max(0, target);
									MusicPlayer.seek(target);
									say(c.getSource(), "Lompat ke " + WalkmanScreen.time(target));
									return 1;
								})))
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
