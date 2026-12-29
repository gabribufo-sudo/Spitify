# Spitify v5.9.6 Comprehensive Update & Package Generation

## Overview
This plan covers all requested updates for mobile (`app/`) and desktop (`desktop/`), Discord/Telegram link revisions, and building/generating all 3 store packages (`v5.9.6`) on the Desktop (`C:\Users\gabri\Desktop\`):
1. **Initial Welcome & Native Spitify Account:** Clean pill buttons, onboarding completion flag (`has_completed_initial_onboarding`), account connection dialog (YouTube Music at top, Spotify, ListenBrainz), cloud sync.
2. **Community Join Dialog & "Sviluppato da Gabribu":** "Unisciti alle community" shown once at 1st login (Discord & Telegram only, no website button), About section under "Sviluppato da Gabribu" with Website, Discord, and Telegram buttons. Complete revision of Discord and Telegram URLs.
3. **Connectors, Connect Device Selector & Metronome:** Clean up Connectors screen cards, remove PC Queue from Desktop connection screen, update Player device selector ("Questo dispositivo" / "Dispositivo connesso" / "Collega un dispositivo"), separate Metronome Measures (`2/4..7/8`) and Subdivisions (`1/4, 1/8, 3/8, 1/16`).
4. **Version Bump & Store Packaging (`v5.9.6`):**
   - Google Play: `versionCode = 82`, `versionName = "5.9.6"` -> `C:\Users\gabri\Desktop\Spitify-GooglePlay-v5.9.6.aab` & device install.
   - Microsoft Store: `5.9.6.0` -> `C:\Users\gabri\Desktop\Spitify-MicrosoftStore-v5.9.6.msix`.
   - Linux Flathub: `v5.9.6` -> `C:\Users\gabri\Desktop\Spitify-Linux-Flathub-v5.9.6/` & git push to `new-pr` on fork.

## Proposed Changes

### [Mobile App (`app/`) & Desktop (`desktop/`)]

#### [MODIFY] [LoginScreen.kt](file:///C:/Users/gabri/StudioProjects/Spitify/app/src/main/java/com/gabribu/spitify/ui/auth/LoginScreen.kt)
- Update welcome buttons to simple clean round pills (warm red/salmon for `Accedi con Spitify`, dark clean for `Crea account`, `Continua come ospite`, `Ripristina backup`).
- Save `has_completed_initial_onboarding = true`.
- Implement account connection dialog ("Connetti altri account") immediately following login/signup: YouTube Music (top), Spotify, ListenBrainz + Continue/Skip.

#### [MODIFY] [SettingsAboutSection.kt](file:///C:/Users/gabri/StudioProjects/Spitify/app/src/main/java/com/gabribu/spitify/ui/settings/SettingsAboutSection.kt)
- Update "Sviluppato da Gabribu" section to include Website, Discord, and Telegram action buttons.
- Ensure "Unisciti alle community" dialog appears once at first login (without website button, only Discord and Telegram + "Ok, grazie").
- Revise all Discord and Telegram URLs across the codebase to official active links.

#### [MODIFY] [SettingsConnectorsSection.kt](file:///C:/Users/gabri/StudioProjects/Spitify/app/src/main/java/com/gabribu/spitify/ui/settings/SettingsConnectorsSection.kt) & related settings screens
- Remove top dual header "Collega i tuoi account" in Connectors screen, leaving direct large cards.
- Remove "Coda PC" section from Desktop connection screen.

#### [MODIFY] [FullPlayer.kt](file:///C:/Users/gabri/StudioProjects/Spitify/app/src/main/java/com/gabribu/spitify/ui/player/FullPlayer.kt) / Player controls
- Update device selector in Player: show "Questo dispositivo" ("Telefono") at top, "Dispositivo connesso" ("Computer") below if connected (with volume and progress control), or "Collega un dispositivo" ("Collegamento Desktop") button opening Wi-Fi/QR pairing.

#### [MODIFY] [MetronomeScreen.kt](file:///C:/Users/gabri/StudioProjects/Spitify/app/src/main/java/com/gabribu/spitify/ui/metronome/MetronomeScreen.kt)
- Keep Measures (`2/4..7/8`) and Subdivisions (`1/4, 1/8, 3/8, 1/16`) clearly separated.

#### [MODIFY] [build.gradle.kts](file:///C:/Users/gabri/StudioProjects/Spitify/app/build.gradle.kts) & [tauri.conf.json](file:///C:/Users/gabri/StudioProjects/Spitify/desktop/src-tauri/tauri.conf.json)
- Bump version to `v5.9.6` (`versionCode = 82` for Play, `5.9.6.0` for MSIX, Flathub).

## Verification Plan

### Automated & Build Verification
- Compile `:app:bundlePlayStoreRelease` and `:app:installPlayStoreRelease`.
- Build Desktop MSIX package via Cargo/Tauri.
- Export Flatpak package and git push.
