package com.svreg.amdusias;

import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedWriter;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** setelan Amdusias, disimpan di .minecraft/config/amdusias.properties */
public final class AmdConfig {
	public enum Repeat {
		ALL("semua", "Semua"),
		ONE("satu", "Satu lagu"),
		OFF("mati", "Mati");

		public final String key, label;

		Repeat(String key, String label) {
			this.key = key;
			this.label = label;
		}

		public Repeat next() {
			return values()[(ordinal() + 1) % values().length];
		}

		static Repeat parse(String s) {
			for (Repeat r : values()) {
				if (r.key.equalsIgnoreCase(s.trim())) {
					return r;
				}
			}
			return ALL;
		}
	}

	/** volume Walkman 0..100 (persen). Slider Master di Minecraft tetap ngaruh juga */
	public static volatile int volume = 60;
	/** true = urutan lagu diacak */
	public static volatile boolean shuffle = false;
	/** habis satu lagu: ulang semua playlist, ulang satu lagu, atau berhenti di akhir */
	public static volatile Repeat repeat = Repeat.ALL;
	/** true = musik bawaan Minecraft dimatiin selama lagu kamu muter */
	public static volatile boolean muteVanilla = true;

	public static final int VOLUME_STEP = 10;

	private AmdConfig() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("amdusias.properties");
	}

	public static int clampVolume(int v) {
		return Math.max(0, Math.min(100, v));
	}

	public static void load() {
		Path f = file();
		if (!Files.exists(f)) {
			save();
			return;
		}
		Properties p = new Properties();
		try (InputStream in = Files.newInputStream(f)) {
			p.load(in);
			volume = clampVolume(Integer.parseInt(p.getProperty("volume", "60").trim()));
			shuffle = Boolean.parseBoolean(p.getProperty("acak", "false").trim());
			repeat = Repeat.parse(p.getProperty("ulang", "semua"));
			muteVanilla = Boolean.parseBoolean(p.getProperty("matikan_musik_vanilla", "true").trim());
		} catch (Exception e) {
			Amdusias.LOG.warn("Amdusias: gagal baca {}", f);
		}
	}

	public static void save() {
		Path f = file();
		try {
			Files.createDirectories(f.getParent());
			try (BufferedWriter w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
				w.write("# Amdusias - setelan (bisa juga diubah lewat Walkman: tombol M, atau Options -> tombol Amdusias)\n");
				w.write("\n# volume Walkman 0 - 100. Slider Master di Minecraft tetap ngaruh juga.\n");
				w.write("volume=" + volume + "\n");
				w.write("\n# true = urutan lagu diacak, false = urut sesuai nama file\n");
				w.write("acak=" + shuffle + "\n");
				w.write("\n# habis satu lagu: semua (ulang playlist), satu (ulang lagu yang sama), mati (berhenti di lagu terakhir)\n");
				w.write("ulang=" + repeat.key + "\n");
				w.write("\n# true = musik bawaan Minecraft dimatiin selama lagu kamu muter, biar nggak tabrakan\n");
				w.write("matikan_musik_vanilla=" + muteVanilla + "\n");
			}
		} catch (Exception e) {
			Amdusias.LOG.warn("Amdusias: gagal simpan {}", f);
		}
	}
}
