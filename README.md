# Mupple

<p align="center">
  <strong>A Navidrome music player for Android, inspired by Apple Music on iOS.</strong>
  <br />
  A modern listening experience for your self-hosted music library.
</p>

<p align="center">
  <img height="20" src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" />
  <img height="20" src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img height="20" src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img height="20" src="https://img.shields.io/badge/Backend-Navidrome-181717?style=flat-square&logo=navidrome&logoColor=white" />
  <img height="20" src="https://img.shields.io/badge/Status-In%20Development-orange?style=flat-square" />
</p>

---

## Overview

**Mupple** is an Android music player built with Kotlin and Jetpack Compose, designed to bring an Apple Music experience to your self-hosted Navidrome library on Android.

The goal is to combine the freedom of self-hosted music with a clean, modern interface, smooth animations and Liquid Glass effects.

## Features

- **Navidrome integration** : Connect to your music library through the Subsonic API.
- **Background playback** : Keep listening while using other apps.
- **Home** : Recently Played, Recently Added, Most Played, artists and playlists.
- **Library** : Browse your music collection and discover new releases.
- **Now Playing** : A dedicated player with custom controls and album artwork.
- **Lyrics** : Synchronized LRC and TTML lyrics, with LRCLIB fallback.
- **Queue management** : Reorder tracks and use AutoPlay.
- **Scrobbling** : Automatically scrobble tracks to Navidrome after 30 seconds.
- **Dynamic album colors** : Album screens adapt to their cover artwork.
- **Liquid Glass UI** : Translucent components, animations and interactive effects.
- **Themes** : Automatic, Light and Dark modes.
- **Artwork caching** : Cache album covers for faster loading.

## Screenshots

<p align="center">
<img width="864" height="1920" alt="HomeScreen" src="https://github.com/user-attachments/assets/6c93d713-f865-47d8-903c-cc2bda1edeeb" />
<img width="864" height="1920" alt="NowPlayingScreen" src="https://github.com/user-attachments/assets/12c38f49-1708-4492-9a60-861c5d95229e" />
<img width="864" height="1920" alt="LibraryScreen" src="https://github.com/user-attachments/assets/62453077-3e75-4032-be25-b7905e03a64d" />
<img width="864" height="1920" alt="AlbumScreenMenu" src="https://github.com/user-attachments/assets/b179839c-44fb-4d08-823f-8702f1055c5e" />
<img width="864" height="1920" alt="HomeScreenScrollNavbar" src="https://github.com/user-attachments/assets/68865fe9-bebc-4383-a111-6ab555656c10" />
</p>

## Tech Stack

| Technology | Purpose |
|:---|:---|
| Kotlin | Primary language |
| Jetpack Compose | Declarative UI |
| Material 3 | Design components |
| Media3 ExoPlayer | Audio playback |
| Media3 Session | Media session management |
| Coil | Image loading and caching |
| Navidrome / Subsonic API | Music server integration |
| Backdrop | Visual effects |
| Shapes | UI components and effects |

## Requirements

- Android 8.0 (API 26) or later.
- A running Navidrome server.
- A compatible Subsonic API endpoint.

## Development

Mupple is developed using Android Studio.
LLMs are also part of the development workflow, helping accelerate implementation and solve problems. While I have programming experience, limited free time means development may progress at different speeds.

| Component | Version |
|---|---|
| Android Gradle Plugin | 9.4.0 |
| Kotlin Compose Plugin | 2.5.0 |
| Compile SDK | 37.2 |
| Target SDK | 35 |
| Minimum SDK | 26 |
| Compose BOM | 2026.12.00 |
| Media3 | 1.11.2 |
| Coil | 2.7.0 |
| Backdrop | 2.0.2 |
| Shapes | 1.2.1 |

## Roadmap

Mupple is actively evolving. Here's what's planned:

### Playback & Audio
- [ ] Proper audio crossfade.
- [ ] Bit-perfect audio output.
- [ ] Improved playback performance.
- [ ] Automatic scrolling when reordering the queue.

### Library & Discovery
- [ ] Improved search with artist and album results.
- [ ] Search history.
- [ ] Background library synchronization with WorkManager.
- [ ] Offline downloads.
- [ ] Local audio file support.
- [ ] Album descriptions and sharing.

### Interface & Experience
- [ ] Refine the lyrics experience.
- [ ] Fix New and Radio tabs.
- [ ] Further Now Playing UI refinements.
- [ ] Reduce UI lag and improve animations.

## Design Inspiration

The interface takes inspiration from Apple Music on iOS, focusing on its layouts, animations and visual language.

Liquid Glass implementation reference: [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)

## Project Status

Mupple is currently under active development. Features, architecture and interface design are continuously evolving. Expect changes, unfinished features and occasional bugs as the project progresses.

## Contributing

Contributions are welcome! I have a lot of work so the development can take time. If you find a bug, have an idea for a new feature or want to improve Mupple, feel free to open an issue or submit a pull request.

Before submitting a pull request, please open an issue to discuss significant changes.

## License

Mupple is proprietary software. **All rights reserved**.

The source code is publicly available for viewing, learning and collaboration. You are welcome to report issues and submit contributions.

However, copying, redistributing or publishing modified versions of the project is not permitted without prior written permission from the author.
