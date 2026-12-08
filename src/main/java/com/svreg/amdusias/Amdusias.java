package com.svreg.amdusias;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Amdusias: Walkman di dalam Minecraft.
 * Tahap 1 (sekarang): putar MP3 dari folder .minecraft/music, GUI playlist, play/pause, skip, volume, acak, ulang.
 * Semuanya client-side: cuma kamu yang denger, server nggak perlu pasang apa-apa.
 */
public class Amdusias implements ClientModInitializer {
	public static final String MOD_ID = "amdusias";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	private static int ticks;

	@Override
	public void onInitializeClient() {
		LOG.info("Amdusias loaded");
		AmdConfig.load();
		Library.ensureFolder();
		WalkmanScreen.register();
		Hud.register();
		AmdCommands.register();
		ClientTickEvents.END_CLIENT_TICK.register(Amdusias::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> MusicPlayer.shutdown());
	}

	private static void tick(Minecraft mc) {
		WalkmanScreen.tick(mc);

		// pesan "lagi muter apa" dari thread player, ditampilin di atas hotbar
		String msg = MusicPlayer.consumeOverlay();
		if (msg != null && mc.player != null) {
			mc.gui.setOverlayMessage(Component.literal(msg), false);
		}

		// musik bawaan Minecraft dimatiin pas lagu kamu lagi jalan, biar nggak tabrakan.
		// dicek pas lagu mulai, lalu tiap 30 detik (nggak tiap tick, biar jeda musik vanilla nggak numpuk)
		ticks++;
		if (AmdConfig.muteVanilla && MusicPlayer.isPlaying()) {
			if (MusicPlayer.consumeJustStarted() || ticks % 600 == 0) {
				mc.getMusicManager().stopPlaying();
			}
		}
	}
}
