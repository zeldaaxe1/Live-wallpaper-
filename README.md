# Solis — Live Sky Weather & Daylight Live Wallpaper

An Android weather forecast and astronomical daylight/nighttime tracker with a matching native **Live Wallpaper** powered by real-time GPS location, **OpenWeatherMap** (when configured), and automatic **Open-Meteo** fallback.

## Download & Install (Testing Builds)

1. Go to the [**Releases**](https://github.com/zeldaaxe1/Live-wallpaper-/releases) page on your Android phone.
2. Open the latest release and tap **`Solis-v1.4-testing.apk`** under **Assets**.
3. Open the downloaded file and tap **Install** (allow *Install unknown apps* if prompted).

> Future updates built through GitHub Actions reuse the same signing key so you can update in place without uninstalling.

## Features

- **Live Weather Forecast**: Supports **OpenWeatherMap** for the active location and live wallpaper (3-hour & 5-day forecast) with automatic fallback to **Open-Meteo** (hourly & 7-day forecast) when no key is set or rate limits are reached.
- **Severe Weather & Rain Alerts**: Optional local notifications and in-app banners for thunderstorms, rain starting soon, strong wind gusts, and high UV (with 2-hour cooldown deduplication).
- **Daylight & Nighttime Observatory**: Interactive 24-hour solar arc curve (drag to preview any hour), circular celestial dial with live countdown and solar elevation angle, twilight/golden hour schedule, astronomically shaded moon phase, and multi-day daylight trend chart.
- **Accurate GPS Telemetry**: High-accuracy foreground location via Android `FusedLocationProviderClient` with reverse-geocoded place names, decimal & DMS coordinates, accuracy radius (`±m`), and elevation.
- **Animated Live Sky Wallpaper**: Native Android `WallpaperService` with real-time solar sky gradients, rotating sunbeams, shooting stars, volumetric drifting clouds, fog bands, dual-depth rain with splash ripples, swaying snow, and forked lightning storms—paired with a centered frosted-glass forecast card (H/L, humidity, wind, rain %, solar progress bar, and 5-hour strip).
- **Double-Tap Refresh & Night Eco Mode**: Double-tap the wallpaper to refresh weather and GPS immediately, with automatic low-power frame-rate throttling at night/idle and selectable refresh intervals (`5 / 15 / 30 / 60 min`).
- **Global City Search & Units**: Search and compare saved cities across time zones with instant toggles for `°C/°F`, `km/h / mph / m/s`, `hPa / inHg`, and `12h / 24h` time.

## Setting the Live Wallpaper

1. Open **Solis** and grant location access (or pick a city in **Places**).
2. Tap the **wallpaper icon** in the top bar (or the **Live Sky Wallpaper** card in **Places**).
3. Preview time-of-day and weather effect presets, customize which layers are shown, and tap **Set as Live Wallpaper**.

## Optional: Enabling OpenWeatherMap

Solis works out of the box with Open-Meteo. To use **OpenWeatherMap** for your active location and live wallpaper:

1. Create a free API key at [OpenWeatherMap](https://home.openweathermap.org/api_keys). (The free 2.5 plan includes **1,000,000 calls/month** and works without a billing card.)
2. Add it as a secret named **`OPENWEATHER_API_KEY`** in your **AI Studio Secrets panel** (and/or in **GitHub Repository Secrets** for Actions builds).

> **Security note**: Any API key included in a client APK can be extracted if the file is inspected. Avoid publishing APKs that contain a personal OpenWeatherMap key in public releases.

## Privacy & Permissions

Solis contains **no ads, analytics, or tracking SDKs**.

- **Location (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`)**: Foreground only, used solely to fetch local weather and compute accurate sunrise/sunset and solar elevation.
- **Notifications (`POST_NOTIFICATIONS`)**: Optional, requested only if you enable **Severe Weather & Rain Alerts**.
- **Internet (`INTERNET`, `ACCESS_NETWORK_STATE`)**: Used only for HTTPS requests to [`api.openweathermap.org`](https://openweathermap.org/) (when configured), [`api.open-meteo.com`](https://open-meteo.com/), and `geocoding-api.open-meteo.com`.
- **Local Storage**: All preferences, saved cities, and the latest wallpaper snapshot stay strictly on your device using Android DataStore.

## Credits

Weather forecast and geocoding data provided by [**OpenWeatherMap**](https://openweathermap.org/) (optional primary) and [**Open-Meteo**](https://open-meteo.com/) (geocoding & fallback).
