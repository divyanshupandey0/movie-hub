# MOVIE HUB

<p align="center">
  <img src="assets/logo.png" alt="Movie Hub Logo" width="100" height="100" style="border-radius: 20px;"/>
</p>

<p align="center">
  <strong>A modern Android entertainment application for discovering and watching movies, web series, anime, live TV, and offline downloads.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Package-com.appmovie-E50914.svg?style=for-the-badge&logo=android&logoColor=white" alt="Package com.appmovie"/>
  <img src="https://img.shields.io/badge/Developer-AYUSH-1E88E5.svg?style=for-the-badge" alt="Developer AYUSH"/>
  <img src="https://img.shields.io/badge/Kotlin-2.2-blue.svg?style=for-the-badge&logo=kotlin" alt="Kotlin"/>
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-green.svg?style=for-the-badge&logo=jetpackcompose" alt="Compose"/>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg?style=for-the-badge" alt="License"/></a>
</p>

---

**Movie Hub** (`com.appmovie`), developed by **AYUSH**, is a modern Android streaming application for discovering and watching **movies, web series, anime, live TV channels, and live sports** — with **offline video downloads** and built-in music streaming. Powered by **Jetpack Compose**, **Material 3**, and **Media3 ExoPlayer**, it brings multiple streaming providers together in a fast, dark-themed mobile experience.

---

## 📱 Screenshots

<p align="center">
  <img src="assets/screenshots/home-screen.png" alt="Home Screen" width="28%" />
  <img src="assets/screenshots/search-screen.png" alt="Search Screen" width="28%" />
  <img src="assets/screenshots/livetv-screen.png" alt="Live TV Screen" width="28%" />
</p>
<p align="center">
  <img src="assets/screenshots/player-screen.png" alt="Video Player Screen" width="80%" />
</p>

---

## 🌟 Key Features

### 🎬 Multi-Source Provider Ecosystem
* **Multi-Provider Switching**: Effortlessly toggle between **MovieBox**, **Castle**, and **AniFam** directly from settings with zero configuration.
* **Regional & Localization Controls**: Full regional support (Indonesia, United States, United Kingdom, India, and more) to access region-tailored catalogues.
* **Local Micro-Engine**: Built-in on-device proxy server that handles dynamic token handshakes, feed routing, and encrypted streaming endpoints seamlessly.

### 📺 OTT Hub & Category Discovery
* **Unified OTT Explorer**: Browse trending and popular titles curated across **Netflix, Prime Video, Disney+, Apple TV+, HBO Max, Crunchyroll, and MX Player**.
* **Personalized Category Management**: Fully customize, reorder, or toggle genre and category rows on your Home screen.
* **Rich Search & Filmography**: Instant search with trending keywords, category filters, actor filmographies, and multi-provider results.

### 📡 Live TV & Live Sports
* **Live TV Channels**: High-availability HLS/DASH streaming across categories: *Sports, Movies, Entertainment, News, Kids, Music, and Documentaries*.
* **Live Sports Hub**: Up-to-the-minute sports match listings, event schedules, and direct low-latency live streams for football, cricket, basketball, and more.

### ⚡ Advanced Media3 Video Player
* **Intuitive Touch Gestures**: Swipe vertical left/right for smooth brightness and volume control; horizontal swipe for high-precision time seeking.
* **Resolution & Stream Control**: Switch between multiple stream qualities (360p, 480p, 720p, 1080p, and 4K UHD).
* **Multi-Audio & Dubs**: Seamless switching between native audio tracks and localized dubs (Hindi, English, etc.).
* **Canvas-Rendered Subtitles**: Native anti-aliased canvas subtitles with crisp typography and sync offset adjustment.
* **Cast & PiP**: Full Picture-in-Picture (PiP) multitasking and Google Cast / DLNA background streaming support.

### 📥 High-Speed Segmented Download Engine
* **Parallel Downloads**: Concurrently download multiple episodes and movies (customizable 1–10 simultaneous downloads).
* **Segmented Connections**: Multi-thread chunked connection accelerator (1–32 connections) for maximum bandwidth saturation.
* **Offline Library**: Integrated in-app downloads library with background progress notifications, pause/resume, and instant offline playback.

### 🎨 Design & Personalization
* **Dark Cinematic Theme**: Deep OLED-optimized dark theme with accent customizations (Cinematic Red, Obsidian, Amber, Neon Emerald).
* **Watchlist & Millisecond History**: Automatically saves playback down to the exact millisecond using Room Database for uninterrupted resumption.

---

## 🛠️ Technology Stack

| Layer | Technologies |
|---|---|
| **UI & Architecture** | 100% Kotlin, Jetpack Compose, Material 3, MVVM + Coroutines & Flow |
| **Media & Playback** | AndroidX Media3 ExoPlayer, Canvas Subtitle Engine, Picture-in-Picture |
| **Networking & HTTP** | Retrofit 2, OkHttp 4, Local In-App HTTP Proxy Server (`LocalMovieBoxServer`) |
| **Local Persistence** | AndroidX Room Database, AndroidX Preferences DataStore |
| **Image Loading** | Coil Compose |
| **Security & Optimization** | R8 Minification, Resource Shrinking, Runtime Integrity Checks |

---

## 🚀 Setup & Configuration

### Optional Firebase Configuration
If you enable Firebase AI or Firebase App Check in future builds, register a new Android app with package name `com.appmovie` in your Firebase Console and place the generated `google-services.json` inside `app/`.

### Release Signing Configuration
Generate your own keystore (do not reuse third-party signing keys) and create `key.properties` in the project root (ignored by Git) before running `assembleRelease`.

---

## 🔨 Build from Source (Generate APK)

### Prerequisites
* **JDK 11+** (or Android Studio's bundled JBR)
* **Android SDK** (API 36)

### 1. Open the Project
Navigate to the project root directory containing `build.gradle.kts` and `gradlew.bat`.

### 2. Generate Debug APK
* **Windows (PowerShell / CMD):**
  ```powershell
  .\gradlew.bat assembleDebug
  ```
* **macOS / Linux:**
  ```bash
  ./gradlew assembleDebug
  ```
The generated APK will be at:
`app/build/outputs/apk/debug/app-debug.apk`

### 3. Generate Release APK
1. Create a `key.properties` file in the root directory with your keystore details:
   ```properties
   storeFile=release-key.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=YOUR_KEY_ALIAS
   keyPassword=YOUR_KEY_PASSWORD
   ```
2. Run the release build:
   * **Windows:**
     ```powershell
     .\gradlew.bat assembleRelease
     ```
   * **macOS / Linux:**
     ```bash
     ./gradlew assembleRelease
     ```
The signed release APK will be at:
`app/build/outputs/apk/release/app-release.apk`

---

## 📄 License & Attributions

This project is licensed under the [MIT License](LICENSE).  
Movie Hub (`com.appmovie`) is developed and maintained by **AYUSH**, with proper credit and copyright notice preserved for the original upstream creator (**solo12345689 / AnyFilm**) in [LICENSE](LICENSE).

---

<p align="center">
  Movie Hub — Developed by <strong>AYUSH</strong>
</p>
