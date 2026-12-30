# Mupple

<p align="center">
  <img width="140" alt="Mupple app icon" src="https://github.com/user-attachments/assets/adf13d81-3d73-47b1-8cb4-52729ea75714" />
</p>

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

 <p align="center">
  <a href="https://t.me/MuppleApp">
    <img src="https://img.shields.io/badge/Telegram-Join%20the%20community-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Join Mupple on Telegram" />
  </a>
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
  <img width="180" alt="home" src="https://github.com/user-attachments/assets/c3bd4986-80ba-486d-b05d-b3e8a731ded8" />
  <img width="180" alt="player" src="https://github.com/user-attachments/assets/0eb447af-192e-4676-89f6-9b8e758ece95" />
  <img width="180" alt="library" src="https://github.com/user-attachments/assets/3c0703ba-c6c6-4120-a239-c24e583d2605" />
  <img width="180" alt="album" src="https://github.com/user-attachments/assets/dbea2ad0-7b5a-4f7a-badb-62bf5c35330a" />
  <img width="180" alt="search" src="https://github.com/user-attachments/assets/3ac7c9d9-2ace-4c50-b71f-ad22d823046e" />
  <img width="180" alt="playlists" src="https://github.com/user-attachments/assets/125cd4c7-9daa-49c8-9e82-14b493dfb8db" />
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
- [x] UPNP Remote volume.
- [ ] Add Casting support.

### Library & Discovery
- [ ] Improved search with artist and album results.
- [x] Search history.
- [ ] Background library synchronization with WorkManager.
- [ ] Offline downloads.
- [x] Local audio file support.
- [ ] Album descriptions and sharing.

### Interface & Experience
- [ ] Refine the lyrics experience.
- [x] Fix New and Radio tabs, and settings screen.
- [ ] Further Now Playing UI refinements.
- [ ] Reduce UI lag and improve animations.
- [ ] Add haptic feedbacks.
- [ ] Add in-app updates.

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

See the [LICENSE](LICENSE) file for details.

The source code is publicly available for viewing, learning and collaboration. You are welcome to report issues and submit contributions.

However, copying, redistributing or publishing modified versions of the project is not permitted without prior written permission from the author.
