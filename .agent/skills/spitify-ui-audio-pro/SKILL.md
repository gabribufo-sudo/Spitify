---
name: spitify-ui-audio-pro
description: >-
  Regole vincolanti per UI Jetpack Compose Canvas 3D ad alte prestazioni (fino a 120fps),
  estetica Liquid Glass, caricamento reale immagini/copertine con fallback garantito,
  motore audio PCM sample-accurate senza delay(), e verifica obbligatoria su dispositivo USB
  nel progetto Spitify.
---

# Spitify UI & Audio Pro

Regole permanenti e vincolanti per ogni modifica UI, animazione, media e audio in Spitify.

## 1. Jetpack Compose Canvas 3D ultra-fluido (fino a 120fps)

- **Zero allocazioni in `onDraw` / `Canvas`:** pre-alloca `Paint`, `Path`, `Matrix`, vettori 3D, shader/gradienti riutilizzabili e array di punti/stelle/particelle fuori dal blocco di disegno (`remember { ... }`). Usa `Path.rewind()` invece di creare nuovi `Path` ad ogni frame.
- **Frame clock continuo e pulito:** pilota animazioni continue con `withFrameNanos` (o `rememberInfiniteTransition` con `LinearEasing` per rotazioni cicliche) usando delta tempo clampato (`coerceIn(0f, 0.05f)`), così gira fluido sia a 60 Hz sia a 120 Hz ProMotion/LTPO senza scatti o salti.
- **Isolamento delle ricomposizioni:** leggi gli stati animati solo dentro `graphicsLayer { ... }` o `Canvas { ... }` (deferred state read). Mai forzare ricomposizione dell'intero albero Composable ad ogni frame.
- **Nessun placeholder vuoto:** ogni elemento 3D, grafica hero, card o visualizzazione deve mostrare geometria ricca e completa con shading, highlight speculari/iridescenti e dati reali fin dal primo frame. Niente riquadri vuoti con solo un'icona `♪` o un testo segnaposto.
- **Pulizia e ciclo di vita:** ferma o sospendi i loop animati quando lo schermo non è visibile / in pausa; gestisci correttamente `DisposableEffect` e non lasciare animazioni attive dopo il dispose.

## 2. Estetica Liquid Glass traslucida coerente

- **Usa i componenti esistenti:** preferisci `LiquidGlassSurface`, `liquidGlassChrome` e `LiquidGlassPreset` del progetto quando adatti; applica il vetro traslucido al chrome che fluttua sopra il contenuto (header, controlli, pillole audio, card poster condivisibili, bottoni circolari).
- **Fallback API < 31:** ogni effetto blur/RenderEffect (API 31+) deve avere un fallback elegante a superficie semitrasparente con bordo sottile speculare per `minSdk 29` e `-PminSdk=24`.
- **Contrasto e leggibilità:** garantisci sempre contrasto elevato su sfondi vibranti o gradienti animati usando scrim discreti, bordi speculari a bassa opacità (`white.copy(alpha = 0.14f..0.28f)`) e tipografia nitida (`tabular` / `tnum` per numeri e classifiche).
- **Coerenza brand:** usa esclusivamente nome e simbolo ufficiale **Spitify** (`SPITIFY WRAPPED 2026`). Nessun logo di terze parti o nomi legacy non richiesti.

## 3. Caricamento reale immagini artisti/copertine con fallback garantito

- **Catena di fallback obbligatoria (mai vuoto):** per ogni artista o brano, risolvi sempre la migliore URL reale disponibile con priorità esplicita:
  1. Thumbnail/foto reale dell'artista (da cronologia, cache locale, database Room, YouTube Music / InnerTube).
  2. Copertina del brano più ascoltato di quell'artista (o Brano #1 per l'hero card).
  3. Qualsiasi altra copertina reale presente nei dati dell'utente (mai lasciare un URL vuoto se esiste un artwork reale correlato).
  4. Solo se l'intero archivio non ha alcun URL immagine valido, fallback artistico coerente (monogramma tipografico + gradiente cromatico ricavato dal nome), mai un box vuoto spento.
- **Risoluzione asincrona e pre-fetch:** arricchisci gli URL mancanti in background (es. via repository YTMusic / database) senza bloccare il primo render, e precarica le immagini con Coil (`ImageRequest` con `crossfade`, dimensioni adeguate e cache disco/memoria abilitate).
- **Card condivisibili / esportazione Bitmap:** per poster e condivisione (`ImageBitmap` / `Bitmap`), attendi e decodifica i bitmap reali via Coil `ImageLoader.execute(...)` con `allowHardware(false)` così l'immagine dell'artista appare realmente anche nella PNG esportata.

## 4. Motore audio PCM sample-accurate senza `delay()`

- **Mai usare `delay()` o timer UI per il timing audio critico** (metronomo, beat sync, cue di transizione, sintesi PCM, click track, stem mixing).
- **Timing sul dominio dei campioni:** calcola ogni evento in frame/campioni esatti (`sampleIndex`, `sampleRate`) dentro callback native C++/Oboe o stream PCM `AudioTrack` in modalità streaming/push con buffer correttamente dimensionati.
- **Sincronizzazione UI -> Audio:** la UI legge la posizione reale dal clock audio (`AudioTimestamp` / contatore campioni atomico dal motore nativo) per animazioni a tempo (beat pulse, luci stage, cursore).
- **Nessuna allocazione o I/O bloccante sul thread audio real-time.**

## 5. Verifica obbligatoria su dispositivo USB

- **Build e installazione reale:** verifica la variante corretta configurata in `app/build.gradle.kts` (es. `:app:installPlayStoreDebug`), compila senza errori e installa sul dispositivo USB collegato (`adb devices`).
- **Smoke test visivo e logcat:** lancia l'app, naviga nella schermata modificata, controlla screenshot reali (`adb exec-out screencap -p` / `studio_ui_state`) verificando che:
  - I dati reali dell'utente siano popolati correttamente (niente `0` ingiustificati, classifiche complete, foto reali visibili).
  - Le animazioni siano fluide e prive di crash/ANR/eccezioni nei log (`logcat`).
- **Trasparenza nella verifica:** riporta sempre esattamente cosa è stato testato sul dispositivo reale e cosa è rimasto fuori verifica (es. build diverse o scenari offline).
