package com.svreg.amdusias;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Mesin pemutar. Jalan di thread sendiri ("Amdusias-Player") biar decode MP3 nggak bikin game patah-patah.
 * MP3 di-decode pakai JLayer (Java murni), lalu suaranya dialirin ke OpenAL, sistem audio yang sama
 * yang dipake Minecraft. Sengaja nggak pakai javax.sound karena di Android (Zalith) belum tentu ada.
 *
 * Cara kerjanya kayak ban berjalan: ada 4 "ember" audio (masing-masing ~0,25 detik).
 * Ember yang udah selesai diputer diisi lagi dengan potongan lagu berikutnya, terus dimasukin antrean lagi.
 */
public final class MusicPlayer {
	public enum State {STOPPED, PLAYING, PAUSED}

	private static final int BUFFER_COUNT = 4;
	private static final ConcurrentLinkedQueue<Runnable> COMMANDS = new ConcurrentLinkedQueue<>();
	private static final Random RNG = new Random();

	// dibaca dari thread game (GUI), ditulis thread player
	private static volatile State state = State.STOPPED;
	private static volatile Path currentPath;
	private static volatile long totalMs;
	private static volatile long elapsedMs;
	private static volatile String overlay;
	private static volatile boolean justStarted;
	private static volatile boolean running;
	/** naik 1 tiap lagu baru dibuka (dipake HUD buat munculin judul) */
	private static volatile int trackSerial;
	private static Thread thread;

	// cuma dipake di thread player
	private static int source;
	private static final List<Integer> allBuffers = new ArrayList<>();
	private static final ArrayDeque<Integer> freeBuffers = new ArrayDeque<>();
	private static final Map<Integer, Integer> bufferFrames = new HashMap<>();
	private static InputStream input;
	private static Bitstream bitstream;
	private static Decoder decoder;
	private static boolean eof;
	private static long fileSize;
	private static long playedFrames;
	private static int badFrames;
	/** berapa lagu berturut-turut yang gagal total; buat jaga-jaga biar nggak lompat-lompat terus */
	private static int failedTracks;
	private static int sampleRate = 44100;
	private static int channels = 2;
	private static int lastVolume = -1;
	private static short[] chunk = new short[48000];
	private static ShortBuffer pcm = BufferUtils.createShortBuffer(48000);

	private MusicPlayer() {
	}

	// ===================== dipanggil dari game / GUI =====================

	public static void play(Path p) {
		send(() -> open(p));
	}

	public static void togglePause() {
		send(MusicPlayer::doTogglePause);
	}

	public static void next() {
		send(MusicPlayer::doNext);
	}

	public static void prev() {
		send(MusicPlayer::doPrev);
	}

	public static void stop() {
		send(MusicPlayer::doStop);
	}

	/** lompat ke posisi tertentu di lagu yang lagi diputer (milidetik dari awal) */
	public static void seek(long ms) {
		send(() -> doSeek(ms));
	}

	public static State state() {
		return state;
	}

	public static boolean isPlaying() {
		return state == State.PLAYING;
	}

	public static Path current() {
		return currentPath;
	}

	public static long elapsedMs() {
		return elapsedMs;
	}

	public static long totalMs() {
		return totalMs;
	}

	public static int trackSerial() {
		return trackSerial;
	}

	/** pesan buat action bar (di atas hotbar); null kalau nggak ada yang baru */
	public static String consumeOverlay() {
		String s = overlay;
		overlay = null;
		return s;
	}

	/** true sekali tiap kali lagu mulai / lanjut dari jeda */
	public static boolean consumeJustStarted() {
		boolean b = justStarted;
		justStarted = false;
		return b;
	}

	public static void shutdown() {
		running = false;
		Thread t = thread;
		if (t != null) {
			t.interrupt();
			try {
				t.join(1000);
			} catch (InterruptedException ignored) {
			}
		}
	}

	private static synchronized void send(Runnable r) {
		if (thread == null || !thread.isAlive()) {
			running = true;
			thread = new Thread(MusicPlayer::loop, "Amdusias-Player");
			thread.setDaemon(true);
			thread.start();
		}
		COMMANDS.add(r);
	}

	// ===================== thread player =====================

	private static void loop() {
		while (running) {
			try {
				Runnable c;
				while ((c = COMMANDS.poll()) != null) {
					c.run();
				}
				if (state == State.PLAYING) {
					pump();
				}
				updateElapsed();
			} catch (Throwable t) {
				Amdusias.LOG.error("Amdusias: error di pemutar ({})", currentPath, t);
				closeStream();
				// satu lagu bermasalah jangan bikin semuanya berhenti: lewatin ke lagu berikutnya.
				// kalau 3 lagu beruntun gagal, baru berhenti.
				if (state == State.PLAYING && ++failedTracks < 3) {
					overlay = "§e[Amdusias] Lagu ini nggak bisa diputer, lanjut: " + Library.title(currentPath);
					try {
						doNext();
					} catch (Throwable t2) {
						state = State.STOPPED;
					}
				} else {
					overlay = "§c[Amdusias] Error: " + t.getMessage();
					state = State.STOPPED;
					failedTracks = 0;
				}
			}
			try {
				Thread.sleep(15);
			} catch (InterruptedException e) {
				break;
			}
		}
		cleanupAl();
	}

	/** OpenAL siap kalau Minecraft udah bikin "context" audio-nya */
	private static boolean alReady() {
		return ALC10.alcGetCurrentContext() != 0;
	}

	private static boolean sourceValid() {
		return source != 0 && alReady() && AL10.alIsSource(source);
	}

	/** bikin source + ember audio. Kalau Minecraft reload sistem suaranya, source lama hilang, jadi dibikin lagi */
	private static boolean ensureSource() {
		if (sourceValid()) {
			return true;
		}
		source = 0;
		allBuffers.clear();
		freeBuffers.clear();
		bufferFrames.clear();
		if (!alReady()) {
			return false;
		}
		AL10.alGetError();
		int s = AL10.alGenSources();
		if (AL10.alGetError() != AL10.AL_NO_ERROR || s == 0) {
			overlay = "§c[Amdusias] Gagal dapet saluran audio, coba lagi nanti";
			state = State.STOPPED;
			return false;
		}
		// suara nempel di kepala pemain (bukan dari posisi di dunia)
		AL10.alSourcei(s, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
		AL10.alSource3f(s, AL10.AL_POSITION, 0f, 0f, 0f);
		AL10.alSourcef(s, AL10.AL_ROLLOFF_FACTOR, 0f);
		AL10.alSourcei(s, AL10.AL_LOOPING, AL10.AL_FALSE);
		for (int i = 0; i < BUFFER_COUNT; i++) {
			int b = AL10.alGenBuffers();
			allBuffers.add(b);
			freeBuffers.add(b);
		}
		source = s;
		lastVolume = -1;
		return true;
	}

	private static void applyVolume() {
		int v = AmdConfig.volume;
		if (v != lastVolume) {
			float g = v / 100f;
			// dikuadratin biar naik-turunnya kerasa rata di telinga
			AL10.alSourcef(source, AL10.AL_GAIN, g * g);
			lastVolume = v;
		}
	}

	private static void pump() {
		if (!ensureSource()) {
			return;
		}
		applyVolume();

		// ember yang udah selesai diputer -> balik ke rak
		int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
		while (processed-- > 0) {
			int b = AL10.alSourceUnqueueBuffers(source);
			Integer f = bufferFrames.remove(b);
			if (f != null) {
				playedFrames += f;
			}
			freeBuffers.add(b);
		}

		// isi ember kosong dengan potongan lagu berikutnya
		while (!eof && !freeBuffers.isEmpty()) {
			int frames = decodeChunk();
			if (frames <= 0) {
				break;
			}
			int b = freeBuffers.poll();
			AL10.alBufferData(b, channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, pcm, sampleRate);
			AL10.alSourceQueueBuffers(source, b);
			bufferFrames.put(b, frames);
			failedTracks = 0;
		}

		int queued = AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED);
		if (queued > 0) {
			// baru mulai, lanjut dari jeda, atau sempet telat ngisi (HP lagi berat) -> jalanin lagi
			if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
				AL10.alSourcePlay(source);
			}
		} else if (eof) {
			onTrackEnd();
		}
	}

	/** decode ~0,25 detik lagu ke pcm. Hasil: jumlah frame (sampel per channel), 0 kalau lagu habis */
	private static int decodeChunk() {
		int target = Math.max(4096, sampleRate * channels / 4);
		int n = 0;
		while (n < target) {
			Header h;
			try {
				h = bitstream.readFrame();
			} catch (BitstreamException e) {
				eof = true;
				break;
			} catch (RuntimeException e) {
				// JLayer kadang salah baca data non-audio (cover album, tag) sebagai frame,
				// lalu crash (misal "Index 15 out of bounds"). Lewatin, cari frame berikutnya.
				if (badFrame()) {
					break;
				}
				continue;
			}
			if (h == null) {
				eof = true;
				break;
			}
			try {
				if (totalMs <= 0) {
					try {
						totalMs = (long) h.total_ms((int) Math.min(Integer.MAX_VALUE, fileSize));
					} catch (RuntimeException ignored) {
						// durasi gagal dihitung dari frame ini, coba lagi di frame berikutnya
					}
				}
				SampleBuffer out = (SampleBuffer) decoder.decodeFrame(h, bitstream);
				int ch = out.getChannelCount();
				int rate = out.getSampleFrequency();
				if (n > 0 && (ch != channels || rate != sampleRate)) {
					// format ganti di tengah file (jarang banget): frame ini dilewatin aja
					continue;
				}
				channels = ch;
				sampleRate = rate;
				int len = out.getBufferLength();
				if (n + len > chunk.length) {
					chunk = Arrays.copyOf(chunk, (n + len) * 2);
				}
				System.arraycopy(out.getBuffer(), 0, chunk, n, len);
				n += len;
				badFrames = 0;
			} catch (DecoderException | RuntimeException e) {
				// frame rusak: lewatin. Kalau rusaknya beruntun kebanyakan, anggap lagu selesai
				if (badFrame()) {
					break;
				}
			} finally {
				try {
					bitstream.closeFrame();
				} catch (RuntimeException ignored) {
				}
			}
		}
		if (n == 0) {
			return 0;
		}
		if (pcm.capacity() < n) {
			pcm = BufferUtils.createShortBuffer(n * 2);
		}
		pcm.clear();
		pcm.put(chunk, 0, n);
		pcm.flip();
		return n / channels;
	}

	/** catat satu frame rusak. true = udah kebanyakan beruntun, lagu dianggap habis */
	private static boolean badFrame() {
		if (++badFrames > 300) {
			Amdusias.LOG.warn("Amdusias: kebanyakan frame rusak di {}, lanjut lagu berikutnya", currentPath);
			eof = true;
			return true;
		}
		return false;
	}

	private static void updateElapsed() {
		if (state == State.STOPPED || !sourceValid()) {
			return;
		}
		int off = AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET);
		elapsedMs = (playedFrames + off) * 1000L / Math.max(1, sampleRate);
	}

	private static void open(Path p) {
		closeStream();
		stopSource();
		if (p == null || !Files.isRegularFile(p)) {
			overlay = "§c[Amdusias] File lagu nggak ketemu";
			state = State.STOPPED;
			return;
		}
		if (!openStream(p)) {
			return;
		}
		playedFrames = 0;
		totalMs = 0;
		elapsedMs = 0;
		channels = 2;
		currentPath = p;
		state = State.PLAYING;
		justStarted = true;
		// kalau judul gaya anime nyala, judulnya udah gede di layar, jadi action bar nggak perlu
		if (!AmdConfig.titleCard) {
			overlay = "♪ " + Library.title(p);
		}
		trackSerial++;
	}

	/** buka file buat dibaca dari awal. false = gagal (pesan error udah diset) */
	private static boolean openStream(Path p) {
		try {
			fileSize = Files.size(p);
			input = new BufferedInputStream(Files.newInputStream(p), 64 * 1024);
			bitstream = new Bitstream(input);
			decoder = new Decoder();
		} catch (Exception e) {
			Amdusias.LOG.warn("Amdusias: gagal buka {}", p, e);
			overlay = "§c[Amdusias] Gagal buka: " + Library.title(p);
			closeStream();
			state = State.STOPPED;
			return false;
		}
		eof = false;
		badFrames = 0;
		return true;
	}

	/**
	 * Lompat ke posisi lagu. MP3 nggak punya "daftar isi" waktu, jadi caranya: buka file dari awal,
	 * terus lewatin frame demi frame (cuma baca header-nya, nggak di-decode) sampai waktunya pas.
	 * Ini cepet karena tiap frame cuma ~26 milidetik dan header-nya kecil.
	 */
	private static void doSeek(long targetMs) {
		Path p = currentPath;
		if (state == State.STOPPED || p == null) {
			return;
		}
		boolean wasPaused = state == State.PAUSED;
		long total = totalMs;
		long target = Math.max(0, total > 0 ? Math.min(targetMs, total - 500) : targetMs);

		closeStream();
		stopSource();
		if (!openStream(p)) {
			return;
		}
		float acc = 0f;
		int rate = sampleRate;
		while (acc < target) {
			Header h;
			try {
				h = bitstream.readFrame();
			} catch (BitstreamException e) {
				eof = true;
				break;
			} catch (RuntimeException e) {
				if (badFrame()) {
					break;
				}
				continue;
			}
			if (h == null) {
				eof = true;
				break;
			}
			try {
				acc += h.ms_per_frame();
				rate = h.frequency();
				badFrames = 0;
			} catch (RuntimeException e) {
				if (badFrame()) {
					break;
				}
			} finally {
				try {
					bitstream.closeFrame();
				} catch (RuntimeException ignored) {
				}
			}
		}
		sampleRate = rate;
		playedFrames = (long) (acc * rate / 1000f);
		elapsedMs = (long) acc;
		// kalau tadi dijeda, tetap dijeda di posisi baru; pump() ngisi audio lagi pas dilanjut
		state = wasPaused ? State.PAUSED : State.PLAYING;
	}

	private static void closeStream() {
		try {
			if (bitstream != null) {
				bitstream.close();
			}
		} catch (Exception ignored) {
		}
		try {
			if (input != null) {
				input.close();
			}
		} catch (Exception ignored) {
		}
		bitstream = null;
		input = null;
		decoder = null;
		eof = true;
	}

	/** hentiin suara dan kosongin antrean ember */
	private static void stopSource() {
		if (!sourceValid()) {
			return;
		}
		AL10.alSourceStop(source);
		AL10.alSourcei(source, AL10.AL_BUFFER, 0);
		freeBuffers.clear();
		freeBuffers.addAll(allBuffers);
		bufferFrames.clear();
	}

	private static void doTogglePause() {
		switch (state) {
			case PLAYING -> {
				if (sourceValid()) {
					AL10.alSourcePause(source);
				}
				state = State.PAUSED;
				overlay = "❚❚ Dijeda";
			}
			case PAUSED -> {
				// pump() yang nyalain lagi source-nya
				state = State.PLAYING;
				justStarted = true;
				overlay = "♪ " + Library.title(currentPath);
			}
			case STOPPED -> {
				Path p = currentPath;
				if (p == null || !Files.isRegularFile(p)) {
					List<Path> list = Library.scan();
					p = list.isEmpty() ? null : list.get(0);
				}
				if (p == null) {
					overlay = "§e[Amdusias] Folder music masih kosong, taruh file .mp3 dulu";
					return;
				}
				open(p);
			}
		}
	}

	private static List<Path> playlist() {
		List<Path> list = Library.tracks();
		return list.isEmpty() ? Library.scan() : list;
	}

	private static void doNext() {
		List<Path> list = playlist();
		if (list.isEmpty()) {
			doStop();
			overlay = "§e[Amdusias] Folder music masih kosong, taruh file .mp3 dulu";
			return;
		}
		int i = list.indexOf(currentPath);
		int n;
		if (AmdConfig.shuffle && list.size() > 1) {
			do {
				n = RNG.nextInt(list.size());
			} while (n == i);
		} else {
			n = (i + 1) % list.size();
		}
		open(list.get(n));
	}

	private static void doPrev() {
		List<Path> list = playlist();
		if (list.isEmpty()) {
			return;
		}
		// udah lewat 3 detik: ulang dari awal lagu ini (kayak pemutar musik biasa)
		if (currentPath != null && elapsedMs > 3000) {
			open(currentPath);
			return;
		}
		int i = list.indexOf(currentPath);
		int n = i <= 0 ? list.size() - 1 : i - 1;
		open(list.get(n));
	}

	private static void doStop() {
		closeStream();
		stopSource();
		state = State.STOPPED;
		elapsedMs = 0;
		playedFrames = 0;
	}

	private static void onTrackEnd() {
		switch (AmdConfig.repeat) {
			case ONE -> open(currentPath);
			case ALL -> doNext();
			case OFF -> {
				List<Path> list = playlist();
				int i = list.indexOf(currentPath);
				if (!AmdConfig.shuffle && (i < 0 || i >= list.size() - 1)) {
					doStop();
				} else {
					doNext();
				}
			}
		}
	}

	private static void cleanupAl() {
		closeStream();
		try {
			if (sourceValid()) {
				AL10.alSourceStop(source);
				AL10.alSourcei(source, AL10.AL_BUFFER, 0);
				AL10.alDeleteSources(source);
				for (int b : allBuffers) {
					AL10.alDeleteBuffers(b);
				}
			}
		} catch (Throwable ignored) {
		}
		source = 0;
		state = State.STOPPED;
	}
}
