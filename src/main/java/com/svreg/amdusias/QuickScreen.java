package com.svreg.amdusias;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Panel cepat: tekan M pas lagi main, muncul panel kecil di atas hotbar.
 * Dunia game tetap kelihatan (nggak digelapin / diblur), game nggak di-pause.
 * Isinya kontrol yang paling sering dipake; daftar lagu lengkap lewat tombol "Daftar".
 * Warna panel ngikutin waktu di game, sama kayak mini player.
 */
public class QuickScreen extends Screen {
	private static final int W = 232, H = 62;

	private int px, py;
	private Button playBtn;

	public QuickScreen() {
		super(Component.literal("Amdusias"));
	}

	@Override
	protected void init() {
		px = this.width / 2 - W / 2;
		// di atas hotbar (hotbar ~22 piksel + jarak)
		py = this.height - 22 - 10 - H;

		int y = py + H - 26;
		int x = px + 6;
		this.addRenderableWidget(Button.builder(Component.literal("<<"), b -> MusicPlayer.prev())
				.pos(x, y).size(26, 20).build());
		x += 28;
		playBtn = this.addRenderableWidget(Button.builder(Component.literal("Putar"), b -> MusicPlayer.togglePause())
				.pos(x, y).size(44, 20).build());
		x += 46;
		this.addRenderableWidget(Button.builder(Component.literal(">>"), b -> MusicPlayer.next())
				.pos(x, y).size(26, 20).build());
		x += 32;
		this.addRenderableWidget(Button.builder(Component.literal("-"), b -> changeVolume(-AmdConfig.VOLUME_STEP))
				.pos(x, y).size(20, 20)
				.tooltip(Tooltip.create(Component.literal("Kecilin volume")))
				.build());
		x += 22;
		this.addRenderableWidget(Button.builder(Component.literal("+"), b -> changeVolume(AmdConfig.VOLUME_STEP))
				.pos(x, y).size(20, 20)
				.tooltip(Tooltip.create(Component.literal("Gedein volume")))
				.build());
		x += 26;
		this.addRenderableWidget(Button.builder(Component.literal("Daftar"), b -> this.minecraft.setScreen(new WalkmanScreen(null)))
				.pos(x, y).size(42, 20)
				.tooltip(Tooltip.create(Component.literal("Buka Walkman lengkap: daftar lagu dan setelan")))
				.build());
		x += 44;
		this.addRenderableWidget(Button.builder(Component.literal("x"), b -> this.onClose())
				.pos(x, y).size(16, 20)
				.tooltip(Tooltip.create(Component.literal("Tutup panel")))
				.build());
		refresh();
	}

	private void changeVolume(int delta) {
		AmdConfig.volume = AmdConfig.clampVolume(AmdConfig.volume + delta);
		AmdConfig.save();
	}

	private void refresh() {
		if (playBtn != null) {
			playBtn.setMessage(Component.literal(MusicPlayer.isPlaying() ? "Jeda" : "Putar"));
		}
	}

	@Override
	public void tick() {
		super.tick();
		refresh();
	}

	/** sengaja kosong: dunia game nggak digelapin atau diblur */
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		float n = Hud.nightAmount(this.minecraft);
		int bg = Hud.argb(0xE0, Hud.mix(Hud.BG_DAY, Hud.BG_NIGHT, n));
		int border = Hud.argb(0xFF, Hud.mix(Hud.BORDER_DAY, Hud.BORDER_NIGHT, n));
		int text = Hud.argb(0xFF, Hud.mix(Hud.TEXT_DAY, Hud.TEXT_NIGHT, n));
		int accent = Hud.argb(0xFF, Hud.mix(Hud.ACCENT_DAY, Hud.ACCENT_NIGHT, n));
		int track = Hud.argb(0xFF, Hud.mix(Hud.TRACK_DAY, Hud.TRACK_NIGHT, n));

		// panel + garis tepi
		g.fill(px, py, px + W, py + H, bg);
		g.fill(px, py, px + W, py + 1, border);
		g.fill(px, py + H - 1, px + W, py + H, border);
		g.fill(px, py, px + 1, py + H, border);
		g.fill(px + W - 1, py, px + W, py + H, border);

		// baris 1: ikon + judul ... volume
		MusicPlayer.State st = MusicPlayer.state();
		String icon = st == MusicPlayer.State.PAUSED ? "❚❚" : "♪";
		String vol = "Vol " + AmdConfig.volume + "%";
		int volW = this.font.width(vol);
		g.drawString(this.font, icon, px + 6, py + 6, accent, false);
		int tx = px + 6 + this.font.width(icon) + 4;
		String title = st == MusicPlayer.State.STOPPED ? "Ketuk Putar buat mulai" : Library.title(MusicPlayer.current());
		g.drawString(this.font, this.font.plainSubstrByWidth(title, px + W - 6 - volW - 8 - tx), tx, py + 6, text, false);
		g.drawString(this.font, vol, px + W - 6 - volW, py + 6, accent, false);

		// baris 2: progress bar + waktu
		long total = MusicPlayer.totalMs();
		String time = st == MusicPlayer.State.STOPPED ? "" : WalkmanScreen.time(MusicPlayer.elapsedMs()) + (total > 0 ? " / " + WalkmanScreen.time(total) : "");
		int timeW = this.font.width(time);
		int bx1 = px + 6, bx2 = px + W - 6 - (timeW > 0 ? timeW + 6 : 0), by = py + 21;
		g.fill(bx1, by, bx2, by + 3, track);
		if (total > 0 && st != MusicPlayer.State.STOPPED) {
			float p = Math.min(1f, MusicPlayer.elapsedMs() / (float) total);
			g.fill(bx1, by, bx1 + (int) ((bx2 - bx1) * p), by + 3, accent);
		}
		if (timeW > 0) {
			g.drawString(this.font, time, px + W - 6 - timeW, by - 2, text, false);
		}

		// tombol-tombol digambar di atas panel
		super.render(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
