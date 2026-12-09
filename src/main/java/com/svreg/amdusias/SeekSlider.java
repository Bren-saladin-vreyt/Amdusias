package com.svreg.amdusias;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/**
 * Seek bar: bar posisi lagu. Ketuk atau geser ke posisi mana aja buat lompat ke menit/detik itu.
 * Tulisan di tengahnya "waktu sekarang / durasi". Pas digeser, tulisannya nunjukin posisi tujuan.
 *
 * Lompatnya baru dijalanin setelah jari berhenti geser sebentar (0,35 detik),
 * biar nggak lompat puluhan kali selama digeser.
 */
public class SeekSlider extends AbstractSliderButton {
	private static final long SETTLE_MS = 350;
	private static final long HOLD_MS = 700;

	private boolean pending;
	private long lastUserChange;
	private long holdUntil;

	public SeekSlider(int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty(), 0.0);
		syncTick();
	}

	@Override
	protected void updateMessage() {
		long total = MusicPlayer.totalMs();
		if (MusicPlayer.state() == MusicPlayer.State.STOPPED || total <= 0) {
			this.setMessage(Component.literal("-:-- / -:--"));
			return;
		}
		long pos = pending ? (long) (this.value * total) : MusicPlayer.elapsedMs();
		this.setMessage(Component.literal(WalkmanScreen.time(pos) + " / " + WalkmanScreen.time(total)));
	}

	/** dipanggil Minecraft tiap kali pemain ngetuk / geser slider */
	@Override
	protected void applyValue() {
		pending = true;
		lastUserChange = System.currentTimeMillis();
	}

	/** panggil tiap tick dari layar yang make slider ini */
	public void syncTick() {
		long now = System.currentTimeMillis();
		long total = MusicPlayer.totalMs();
		this.active = MusicPlayer.state() != MusicPlayer.State.STOPPED && total > 0;

		if (pending) {
			if (now - lastUserChange > SETTLE_MS) {
				MusicPlayer.seek((long) (this.value * total));
				pending = false;
				// tahan posisi slider sebentar sampai pemutar selesai lompat, biar nggak loncat balik
				holdUntil = now + HOLD_MS;
			}
		} else if (now > holdUntil) {
			this.value = total > 0 ? Math.max(0.0, Math.min(1.0, MusicPlayer.elapsedMs() / (double) total)) : 0.0;
		}
		updateMessage();
	}
}
