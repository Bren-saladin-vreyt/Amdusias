package com.svreg.amdusias;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Walkman lengkap: Esc -> tombol Walkman, Options -> tombol Amdusias, tombol "Daftar" di panel cepat (M), atau /amdusias.
 * Tombol-tombolnya sengaja gede biar enak diketuk di HP.
 */
public class WalkmanScreen extends Screen {
	private static KeyMapping keyMenu, keyPause, keyNext;
	private static boolean openNextTick = false;

	private static final int ROW = 22;

	private final Screen parent;
	private List<Path> tracks = List.of();
	private final List<Button> songButtons = new ArrayList<>();
	private int page = 0;
	private int perPage = 1;
	private int listTop;
	private SeekSlider seek;
	private Button playBtn, volBtn, shuffleBtn, repeatBtn, pagePrevBtn, pageNextBtn, miniBtn, posBtn, titleBtn;

	public WalkmanScreen(Screen parent) {
		super(Component.literal("Amdusias - Walkman"));
		this.parent = parent;
	}

	public static void register() {
		// tombol "Amdusias" di menu Options (di bawah tombol ResVRG kalau mod itu juga kepasang),
		// plus tombol "Walkman" di menu pause (Esc) biar cepet dibuka dari HP
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof PauseScreen) {
				Screens.getButtons(screen).add(Button.builder(Component.literal("♪ Walkman"), b -> client.setScreen(new WalkmanScreen(screen)))
						.pos(6, 6).size(70, 20)
						.tooltip(Tooltip.create(Component.literal("Amdusias: daftar lagu dan setelan")))
						.build());
			}
			if (screen instanceof OptionsScreen) {
				Screens.getButtons(screen).add(Button.builder(Component.literal("Amdusias"), b -> client.setScreen(new WalkmanScreen(screen)))
						.pos(6, 30).size(64, 20)
						.tooltip(Tooltip.create(Component.literal("Walkman: putar MP3 dari folder .minecraft/music")))
						.build());
			}
		});
		keyMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.amdusias.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, KeyMapping.Category.MISC));
		keyPause = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.amdusias.pause", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, KeyMapping.Category.MISC));
		keyNext = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.amdusias.next", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, KeyMapping.Category.MISC));
	}

	/** dari perintah chat: layar chat nutup dulu, jadi Walkman dibuka tick berikutnya */
	public static void openSoon() {
		openNextTick = true;
	}

	public static void tick(Minecraft mc) {
		if (openNextTick && mc.screen == null) {
			openNextTick = false;
			mc.setScreen(new WalkmanScreen(null));
		}
		if (keyMenu != null) {
			// M = panel cepat di atas hotbar (dunia tetap kelihatan). Walkman lengkap lewat tombol "Daftar" di panel
			while (keyMenu.consumeClick()) {
				if (mc.screen == null) {
					mc.setScreen(new QuickScreen());
				}
			}
			while (keyPause.consumeClick()) {
				MusicPlayer.togglePause();
			}
			while (keyNext.consumeClick()) {
				MusicPlayer.next();
			}
		}
	}

	static String time(long ms) {
		long s = Math.max(0, ms / 1000);
		return (s / 60) + ":" + String.format("%02d", s % 60);
	}

	@Override
	protected void init() {
		tracks = Library.scan();
		songButtons.clear();
		int cx = this.width / 2;

		// baris 1: kontrol utama
		int bw = 60, gap = 4;
		int x = cx - (bw * 4 + gap * 3) / 2;
		int y = 44;
		// seek bar: ketuk / geser buat lompat ke menit-detik tertentu
		int sw2 = Math.min(300, this.width - 20);
		seek = this.addRenderableWidget(new SeekSlider(cx - sw2 / 2, y, sw2, 20));
		y += 24;
		this.addRenderableWidget(Button.builder(Component.literal("<< Prev"), b -> MusicPlayer.prev())
				.pos(x, y).size(bw, 20).build());
		playBtn = this.addRenderableWidget(Button.builder(Component.literal("Putar"), b -> MusicPlayer.togglePause())
				.pos(x + (bw + gap), y).size(bw, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Next >>"), b -> MusicPlayer.next())
				.pos(x + (bw + gap) * 2, y).size(bw, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Stop"), b -> MusicPlayer.stop())
				.pos(x + (bw + gap) * 3, y).size(bw, 20).build());

		// baris 2: volume, acak, ulang
		y += 24;
		int w2 = 24 + 70 + 24 + 80 + 100 + gap * 4;
		x = cx - w2 / 2;
		this.addRenderableWidget(Button.builder(Component.literal("-"), b -> changeVolume(-AmdConfig.VOLUME_STEP))
				.pos(x, y).size(24, 20).build());
		volBtn = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
				})
				.pos(x + 24 + gap, y).size(70, 20)
				.tooltip(Tooltip.create(Component.literal("Volume Walkman. Slider Master di Minecraft tetap ngaruh juga.")))
				.build());
		volBtn.active = false;
		this.addRenderableWidget(Button.builder(Component.literal("+"), b -> changeVolume(AmdConfig.VOLUME_STEP))
				.pos(x + 24 + 70 + gap * 2, y).size(24, 20).build());
		shuffleBtn = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
					AmdConfig.shuffle = !AmdConfig.shuffle;
					AmdConfig.save();
				})
				.pos(x + 24 + 70 + 24 + gap * 3, y).size(80, 20).build());
		repeatBtn = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
					AmdConfig.repeat = AmdConfig.repeat.next();
					AmdConfig.save();
				})
				.pos(x + 24 + 70 + 24 + 80 + gap * 4, y).size(100, 20)
				.tooltip(Tooltip.create(Component.literal("Habis satu lagu: ulang semua playlist, ulang lagu yang sama, atau berhenti di lagu terakhir.")))
				.build());

		// baris 3: tampilan di layar (mini player + judul gaya anime)
		y += 24;
		int w3 = 110 + 100 + 100 + gap * 2;
		x = cx - w3 / 2;
		miniBtn = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
					AmdConfig.miniPlayer = !AmdConfig.miniPlayer;
					AmdConfig.save();
				})
				.pos(x, y).size(110, 20)
				.tooltip(Tooltip.create(Component.literal("Mini player kecil di pojok layar. Warnanya ngikutin waktu: siang cerah, malam ungu sejuk.")))
				.build());
		posBtn = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
					AmdConfig.miniPos = AmdConfig.miniPos.next();
					AmdConfig.save();
				})
				.pos(x + 110 + gap, y).size(100, 20)
				.tooltip(Tooltip.create(Component.literal("Pojok tempat mini player.")))
				.build());
		titleBtn = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
					AmdConfig.titleCard = !AmdConfig.titleCard;
					AmdConfig.save();
				})
				.pos(x + 110 + 100 + gap * 2, y).size(100, 20)
				.tooltip(Tooltip.create(Component.literal("Judul lagu muncul gede di tengah atas pas lagu mulai, lalu pudar.")))
				.build());

		// daftar lagu, dibagi per halaman
		listTop = y + 24 + 14;
		int bottomRows = 2 * 24 + 4;
		perPage = Math.max(1, (this.height - bottomRows - listTop) / ROW);
		int lw = Math.min(300, this.width - 20);
		for (int i = 0; i < perPage; i++) {
			final int slot = i;
			Button b = this.addRenderableWidget(Button.builder(Component.empty(), btn -> {
						int idx = page * perPage + slot;
						if (idx < tracks.size()) {
							MusicPlayer.play(tracks.get(idx));
						}
					})
					.pos(cx - lw / 2, listTop + i * ROW).size(lw, 20).build());
			songButtons.add(b);
		}

		// halaman + muat ulang
		y = this.height - 52;
		pagePrevBtn = this.addRenderableWidget(Button.builder(Component.literal("< Hal"), b -> {
					page = Math.max(0, page - 1);
					refresh();
				})
				.pos(cx - 150, y).size(70, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Muat ulang"), b -> {
					tracks = Library.scan();
					page = Math.min(page, pageCount() - 1);
					refresh();
				})
				.pos(cx - 50, y).size(100, 20)
				.tooltip(Tooltip.create(Component.literal("Baca ulang folder music (habis nambah / hapus lagu).")))
				.build());
		pageNextBtn = this.addRenderableWidget(Button.builder(Component.literal("Hal >"), b -> {
					page = Math.min(pageCount() - 1, page + 1);
					refresh();
				})
				.pos(cx + 80, y).size(70, 20).build());

		this.addRenderableWidget(Button.builder(Component.literal("Selesai"), b -> this.onClose())
				.pos(cx - 60, this.height - 28).size(120, 20).build());

		// langsung buka halaman yang ada lagu yang lagi diputer
		int cur = tracks.indexOf(MusicPlayer.current());
		page = cur >= 0 ? cur / perPage : Math.min(page, pageCount() - 1);
		refresh();
	}

	private int pageCount() {
		return Math.max(1, (tracks.size() + perPage - 1) / perPage);
	}

	private void changeVolume(int delta) {
		AmdConfig.volume = AmdConfig.clampVolume(AmdConfig.volume + delta);
		AmdConfig.save();
		refresh();
	}

	private static Component onOff(String label, boolean v) {
		return Component.empty()
				.append(Component.literal(label))
				.append(Component.literal(v ? "ON" : "OFF").withStyle(v ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	/** perbarui tulisan di tombol-tombol sesuai status pemutar */
	private void refresh() {
		if (playBtn == null) {
			return;
		}
		playBtn.setMessage(Component.literal(MusicPlayer.isPlaying() ? "Jeda" : "Putar"));
		volBtn.setMessage(Component.literal("Vol " + AmdConfig.volume + "%"));
		shuffleBtn.setMessage(onOff("Acak: ", AmdConfig.shuffle));
		repeatBtn.setMessage(Component.literal("Ulang: " + AmdConfig.repeat.label));
		miniBtn.setMessage(onOff("Mini player: ", AmdConfig.miniPlayer));
		posBtn.setMessage(Component.literal(AmdConfig.miniPos.label));
		posBtn.active = AmdConfig.miniPlayer;
		titleBtn.setMessage(onOff("Judul: ", AmdConfig.titleCard));

		Path cur = MusicPlayer.current();
		int lw = songButtons.isEmpty() ? 300 : songButtons.get(0).getWidth();
		for (int i = 0; i < songButtons.size(); i++) {
			Button b = songButtons.get(i);
			int idx = page * perPage + i;
			if (idx < tracks.size()) {
				Path p = tracks.get(idx);
				boolean playing = p.equals(cur) && MusicPlayer.state() != MusicPlayer.State.STOPPED;
				String name = this.font.plainSubstrByWidth((idx + 1) + ". " + Library.title(p), lw - 24);
				b.setMessage(playing
						? Component.literal("♪ " + name).withStyle(ChatFormatting.YELLOW)
						: Component.literal(name));
				b.visible = true;
			} else {
				b.visible = false;
			}
		}
		pagePrevBtn.active = page > 0;
		pageNextBtn.active = page < pageCount() - 1;
	}

	@Override
	public void tick() {
		super.tick();
		refresh();
		if (seek != null) {
			seek.syncTick();
		}
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		int cx = this.width / 2;
		g.drawCenteredString(this.font, this.title, cx, 8, 0xFFB98CFF);

		MusicPlayer.State st = MusicPlayer.state();
		String now = st == MusicPlayer.State.STOPPED ? "Nggak ada lagu yang diputer" : Library.title(MusicPlayer.current());
		g.drawCenteredString(this.font, this.font.plainSubstrByWidth(now, this.width - 20), cx, 21, 0xFFFFFFFF);
		if (st == MusicPlayer.State.PAUSED) {
			g.drawCenteredString(this.font, "(dijeda)", cx, 32, 0xFFAAAAAA);
		}

		if (tracks.isEmpty()) {
			int y = listTop + 4;
			g.drawCenteredString(this.font, "Belum ada lagu.", cx, y, 0xFFFFFF55);
			g.drawCenteredString(this.font, "Taruh file .mp3 di folder:", cx, y + 12, 0xFFE0E0E0);
			g.drawCenteredString(this.font, this.font.plainSubstrByWidth(Library.folder().toString(), this.width - 20), cx, y + 24, 0xFF7FDBFF);
			g.drawCenteredString(this.font, "lalu ketuk Muat ulang.", cx, y + 36, 0xFFE0E0E0);
		} else {
			g.drawCenteredString(this.font, "Daftar lagu: " + tracks.size() + "   |   Hal " + (page + 1) + "/" + pageCount(), cx, listTop - 11, 0xFFE0E0E0);
		}
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
