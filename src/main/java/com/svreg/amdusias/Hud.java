package com.svreg.amdusias;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Tampilan di layar selama main:
 * 1. Mini player di pojok. Warnanya ngikutin waktu di game biar nyatu sama SvregSky Shader:
 *    siang = krem cerah + hijau segar, malam = ungu-biru + tosca aurora. Pindahnya pelan pas senja / subuh.
 * 2. Judul lagu gaya anime: muncul gede di tengah atas pas lagu mulai, lalu pudar.
 */
public final class Hud {
	private static final long TITLE_MS = 4500;
	private static final float TITLE_SCALE = 1.6f;

	// warna siang -> malam (RGB tanpa alpha)
	static final int BG_DAY = 0xFFF6E6, BG_NIGHT = 0x1E1A46;
	static final int BORDER_DAY = 0xFFFFFF, BORDER_NIGHT = 0x6F63C9;
	static final int TEXT_DAY = 0x3B4A2A, TEXT_NIGHT = 0xE4DDFF;
	static final int ACCENT_DAY = 0x7FB04A, ACCENT_NIGHT = 0x8FE3D0;
	static final int TRACK_DAY = 0xD9E8C4, TRACK_NIGHT = 0x3A3470;
	static final int TITLE_DAY = 0xFFF6E0, TITLE_NIGHT = 0xE4DDFF;

	private static int lastSerial = 0;
	private static long titleStart = -1;

	private Hud() {
	}

	public static void register() {
		HudRenderCallback.EVENT.register(Hud::render);
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.options.hideGui) {
			return;
		}
		MusicPlayer.State st = MusicPlayer.state();
		int serial = MusicPlayer.trackSerial();
		if (serial != lastSerial) {
			lastSerial = serial;
			titleStart = System.currentTimeMillis();
		}
		if (st == MusicPlayer.State.STOPPED) {
			titleStart = -1;
			return;
		}
		float night = nightAmount(mc);
		// panel cepat udah nampilin hal yang sama, jadi mini player disembunyiin selama panel kebuka
		if (AmdConfig.miniPlayer && !(mc.screen instanceof QuickScreen)) {
			drawMini(g, mc.font, st, night);
		}
		if (AmdConfig.titleCard && titleStart > 0) {
			drawTitle(g, mc.font, night);
		}
	}

	/** 0 = siang penuh, 1 = malam penuh. Senja & subuh di antaranya */
	static float nightAmount(Minecraft mc) {
		long t = Math.floorMod(mc.level.getDayTime(), 24000L);
		float n;
		if (t < 11000) {
			n = 0f;                              // pagi - sore
		} else if (t < 13500) {
			n = (t - 11000) / 2500f;             // senja
		} else if (t < 22500) {
			n = 1f;                              // malam
		} else {
			n = 1f - (t - 22500) / 1500f;        // subuh
		}
		return n * n * (3f - 2f * n);            // dihaluskan biar transisinya lembut
	}

	static int mix(int a, int b, float f) {
		int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
		int gr = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
		int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * f);
		return (r << 16) | (gr << 8) | bl;
	}

	static int argb(int alpha, int rgb) {
		return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
	}

	private static void drawMini(GuiGraphics g, Font font, MusicPlayer.State st, float n) {
		int w = 150, h = 25, pad = 6;
		int sw = g.guiWidth(), sh = g.guiHeight();
		int x, y;
		switch (AmdConfig.miniPos) {
			case TOP_RIGHT -> {
				x = sw - w - pad;
				y = pad;
			}
			case BOTTOM_LEFT -> {
				x = pad;
				y = sh - h - pad;
			}
			case BOTTOM_RIGHT -> {
				x = sw - w - pad;
				y = sh - h - pad;
			}
			default -> {
				x = pad;
				y = pad;
			}
		}

		int bg = argb(0xD8, mix(BG_DAY, BG_NIGHT, n));
		int border = argb(0xFF, mix(BORDER_DAY, BORDER_NIGHT, n));
		int text = argb(0xFF, mix(TEXT_DAY, TEXT_NIGHT, n));
		int accent = argb(0xFF, mix(ACCENT_DAY, ACCENT_NIGHT, n));
		int track = argb(0xFF, mix(TRACK_DAY, TRACK_NIGHT, n));

		// panel + garis tepi 1 piksel
		g.fill(x, y, x + w, y + h, bg);
		g.fill(x, y, x + w, y + 1, border);
		g.fill(x, y + h - 1, x + w, y + h, border);
		g.fill(x, y, x + 1, y + h, border);
		g.fill(x + w - 1, y, x + w, y + h, border);

		// baris 1: ikon + judul ... waktu
		String icon = st == MusicPlayer.State.PAUSED ? "❚❚" : "♪";
		String time = WalkmanScreen.time(MusicPlayer.elapsedMs());
		int timeW = font.width(time);
		g.drawString(font, icon, x + 6, y + 5, accent, false);
		int titleX = x + 6 + font.width(icon) + 4;
		String title = font.plainSubstrByWidth(Library.title(MusicPlayer.current()), x + w - 6 - timeW - 6 - titleX);
		g.drawString(font, title, titleX, y + 5, text, false);
		g.drawString(font, time, x + w - 6 - timeW, y + 5, text, false);

		// baris 2: progress bar
		int bx1 = x + 6, bx2 = x + w - 6, by = y + h - 7;
		g.fill(bx1, by, bx2, by + 3, track);
		long total = MusicPlayer.totalMs();
		if (total > 0) {
			float p = Math.min(1f, MusicPlayer.elapsedMs() / (float) total);
			g.fill(bx1, by, bx1 + (int) ((bx2 - bx1) * p), by + 3, accent);
		}
	}

	private static void drawTitle(GuiGraphics g, Font font, float n) {
		long age = System.currentTimeMillis() - titleStart;
		if (age > TITLE_MS) {
			titleStart = -1;
			return;
		}
		// muncul 0,6 detik, diam, lalu pudar 1 detik terakhir
		float a = age < 600 ? age / 600f : age > TITLE_MS - 1000 ? (TITLE_MS - age) / 1000f : 1f;
		int alpha = (int) (a * 255);
		if (alpha < 10) {
			return;
		}
		int sw = g.guiWidth();
		int cx = sw / 2;
		int y = 30;
		int accent = mix(ACCENT_DAY, ACCENT_NIGHT, n);
		int white = mix(TITLE_DAY, TITLE_NIGHT, n);

		g.drawCenteredString(font, "~ sekarang diputar ~", cx, y, argb(alpha, accent));

		String title = font.plainSubstrByWidth(Library.title(MusicPlayer.current()), (int) (sw * 0.8f / TITLE_SCALE));
		g.pose().pushMatrix();
		g.pose().translate(cx, y + 13);
		g.pose().scale(TITLE_SCALE, TITLE_SCALE);
		g.drawCenteredString(font, title, 0, 0, argb(alpha, white));
		g.pose().popMatrix();

		// garis bawah yang "memanjang" pas judul muncul
		int full = (int) (font.width(title) * TITLE_SCALE * 0.7f);
		int lw = (int) (full * Math.min(1f, age / 800f));
		int ly = y + 13 + (int) (10 * TITLE_SCALE) + 2;
		g.fill(cx - lw / 2, ly, cx + lw / 2, ly + 1, argb((int) (alpha * 0.8f), white));
	}
}
