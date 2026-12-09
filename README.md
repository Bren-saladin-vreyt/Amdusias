# Amdusias

Walkman di dalam Minecraft: putar file **MP3 kamu sendiri** sambil main. Mod Fabric client-side buat Minecraft 1.21.11, fokus jalan juga di HP (Zalith + MobileGlues).

Namanya diambil dari Amdusias, Duke dalam Ars Goetia yang identik sama musik.

## Cara pakai

1. Taruh file `.mp3` di folder **`.minecraft/music`** (foldernya dibikin otomatis pas game pertama dibuka; subfolder juga kebaca).
2. Pas main, tekan **M**: muncul **panel cepat** kecil di atas hotbar (putar/jeda, prev/next, volume) tanpa nutup dunia game. Di Zalith, tambahin satu tombol "M" di layout kontrol.
   Walkman lengkap (daftar lagu + setelan): tombol **Daftar** di panel cepat, **Esc → ♪ Walkman** (pojok kiri atas), **Options → Amdusias**, atau `/amdusias`.
3. Ketuk lagu buat muter. Ada Prev / Putar-Jeda / Next / Stop, volume, acak, dan ulang (semua / satu lagu / mati).

Musik tetap jalan pas Walkman ditutup. Selama lagu muter ada **mini player** kecil di pojok layar yang warnanya ngikutin waktu di game (siang krem cerah, malam ungu sejuk, nyambung sama SvregSky Shader), dan **judul lagu gaya anime** muncul gede di tengah atas tiap lagu mulai, lalu pudar. Dua-duanya bisa dimatiin, posisi mini player bisa dipindah ke pojok lain. Musik bawaan Minecraft otomatis dimatiin selama lagu kamu muter (bisa diubah di config).

**Seek bar** (di panel cepat dan Walkman): ketuk atau geser buat lompat ke menit/detik mana aja.

Perintah chat: `/amdusias putar`, `next`, `prev`, `stop`, `info`, dan `/amdusias ke 1:30` (lompat ke 1:30; bisa juga `ke 90`, `ke +10`, `ke -10`).
Tombol tambahan (belum di-set, atur sendiri di Controls): putar/jeda, lagu berikutnya.
Setelan: `.minecraft/config/amdusias.properties`.

## Catatan

- Client-side: cuma kamu yang denger. Server nggak perlu pasang apa-apa.
- Lagu nggak dibundel di mod, pakai file milikmu sendiri.
- Decode MP3 pakai [JLayer](https://github.com/umjammer/jlayer) (LGPL), dibundel di dalam jar. Suara dialirin lewat OpenAL milik Minecraft (bukan javax.sound), biar aman di Android.

Rencana: photo mode, lalu mungkin jukebox/speaker.

Download: tab **Releases → latest**. Butuh Fabric API.
