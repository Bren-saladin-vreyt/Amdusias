package com.svreg.amdusias;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** daftar lagu: semua file .mp3 di .minecraft/music (subfolder juga ikut), urut sesuai nama */
public final class Library {
	private static volatile List<Path> tracks = List.of();

	private Library() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("music");
	}

	/** bikin folder music kalau belum ada, biar pemain langsung tahu mau naruh lagu di mana */
	public static void ensureFolder() {
		try {
			Files.createDirectories(folder());
		} catch (Exception e) {
			Amdusias.LOG.warn("Amdusias: gagal bikin folder {}", folder());
		}
	}

	/** baca ulang isi folder */
	public static List<Path> scan() {
		ensureFolder();
		Path root = folder();
		try (Stream<Path> s = Files.walk(root, 4)) {
			tracks = s.filter(Files::isRegularFile)
					.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3"))
					.sorted(Comparator.comparing(p -> root.relativize(p).toString().toLowerCase(Locale.ROOT)))
					.toList();
		} catch (Exception e) {
			Amdusias.LOG.warn("Amdusias: gagal baca folder {}", root, e);
			tracks = List.of();
		}
		return tracks;
	}

	/** daftar terakhir yang dibaca (tanpa baca folder lagi) */
	public static List<Path> tracks() {
		return tracks;
	}

	/** nama lagu = nama file tanpa .mp3 */
	public static String title(Path p) {
		if (p == null) {
			return "-";
		}
		String n = p.getFileName().toString();
		return n.toLowerCase(Locale.ROOT).endsWith(".mp3") ? n.substring(0, n.length() - 4) : n;
	}
}
