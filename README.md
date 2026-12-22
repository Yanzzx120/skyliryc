# Sky Lyrics (Fabric 26.2, client-side)

Fitur: lirik lagu melayang 3D di langit, langit custom (Vanilla, Aurora, Galaxy, Nebula, Sunset, Golden, Pink, Midnight),
HUD pill kaca (now playing, FPS, koordinat), dan menu liquid glass.

## Pakai di Zalith
1. Pasang Fabric Loader 26.2 + Fabric API di Zalith Launcher.
2. Taruh `skylyrics-1.0.0.jar` di folder mods.
3. Di game: tekan Right Shift (map tombol lewat Control layout Zalith) atau ketik `/skylyrics`.
4. Tab Lyrics: isi Artist + Title -> Cari -> putar lagu di Spotify/YouTube dan tekan Play di mod pada saat yang sama.
   Kalau meleset, atur Offset.

Perintah: `/skylyrics`, `/skylyrics song Artis - Judul`, `/skylyrics play|pause|stop`.

## Build
- Lokal: `gradle build` (Java 25) -> `build/libs/skylyrics-1.0.0.jar`
- Tanpa PC: upload isi folder ini ke repo GitHub. Tab Actions -> workflow "build" jalan otomatis -> unduh artifact `skylyrics-jar`.

Kalau versi di `gradle.properties` (loader / loom / fabric_api_version) ditolak, samakan dengan https://fabricmc.net/develop
