# CapracottaCams

App per le webcam, le dirette live, il meteo e i timelapse di **Capracotta** (Appennino Molisano).

[![Android build](https://img.shields.io/badge/Android-Kotlin%20%2F%20Jetpack%20Compose-3DDC84?logo=android&logoColor=white)](#android)
[![iOS build](https://github.com/ferdiben/CapraCams/actions/workflows/ios.yml/badge.svg?branch=ios)](https://github.com/ferdiben/CapraCams/actions/workflows/ios.yml)

## Funzioni

- **Webcam**: Piazza Falconi, Prato Gentile, Sant'Antonio e le altre webcam del paese, con stato online/offline, scatto in fullscreen, zoom, condivisione e salvataggio in Galleria.
- **Live**: dirette streaming HLS con zoom, schermo intero, frecce di navigazione e riconnessione automatica.
- **Meteo**: previsioni orarie e giornaliere di Capracotta.
- **Timelapse**: cattura periodica degli scatti di una webcam, codifica in MP4, archivio locale, condivisione, notifica a fine creazione e programmazione dell'avvio dalla sezione Live.
- **Impostazioni**: riordino trascinabile e attivazione/disattivazione di webcam e dirette live.

## Struttura del repository

| Percorso | Contenuto |
| --- | --- |
| `app/` | App Android nativa (Kotlin, Jetpack Compose) |
| `ios/` | App iOS nativa (SwiftUI, progetto generato con XcodeGen) |
| `.github/workflows/ios.yml` | Build di verifica iOS su GitHub Actions (simulatore) |

## Android

Requisiti: JDK 17 e Android SDK.

```powershell
.\gradlew.bat :app:assembleDebug
```

## iOS

Requisiti: macOS con Xcode 15 o successivo e [XcodeGen](https://github.com/yonaskolb/XcodeGen).

```bash
cd ios
xcodegen generate
open CapracottaCams.xcodeproj
```

Il codice iOS vive sul branch `ios`, separato da `main` (che contiene solo l'app Android). Ad ogni push su `ios` che tocca `ios/`, GitHub Actions compila l'app per il simulatore iOS e pubblica l'artifact `CapracottaCams-simulator` (file `.zip` contenente `CapracottaCams.app`).

> Senza un account Apple Developer l'app non può essere firmata né installata su un iPhone fisico: la build verifica solo la compilazione per il simulatore.
>
> Su iOS il timelapse gira con l'app aperta e per poco dopo il passaggio in background (iOS non consente un servizio continuativo come Android).
