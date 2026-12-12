# Dice Roller 3D (Android)

Native Android 3D tabletop dice roller built with **Kotlin**, **Jetpack Compose (Material 3)**, and a custom **OpenGL ES 3.0** physics & polyhedral rendering engine.

## Features

- **Echte 3D-Polyeder (`d4` bis `d100`)**:
  - `d4` (Tetraeder mit ablesbaren Ecken), `d6`, `d8`, `d10`, `d12`, `d20` und `d100`
  - **d100 Modus in den Einstellungen**: Standardmäßig ein echter `1× d100` (100-seitiger Würfel), optional umschaltbar auf `2× d10` (Zehnerwürfel `00–90` + Einerwürfel `0–9`, wobei `00 + 0 = 100`)
- **Mehrere Würfel gleichzeitig**: Beliebige Würfelkombinationen (z. B. `2d6 + 1d8 + 1d20`) plus fester Modifikator (`+` / `-`)
- **Advantage & Disadvantage**: Würfelt zwei vollständige Sets gleichzeitig, hebt das gewählte Ergebnis hervor und dimmt das verworfene Set auf dem 3D-Brett und im Ergebnis
- **Presets mit Fixwerten**: Eigene Würfel-Presets anlegen, bearbeiten, verwalten und mit einem Tipp würfeln – inklusive positivem oder negativem Fixwert
- **Wurf-Log**: Vollständiger Verlauf mit Zeitstempel, Einzelwürfeln (inkl. `2×d10`-Aufschlüsselung), Modifikator, Advantage/Disadvantage-Markierung und Re-Roll-Button
- **Einstellungen & Auto-Update**:
  - Würfel-Stile (*Obsidian Gold*, *Crimson Velvet*, *Emerald Jade*, *Arcane Indigo*, *Classic Ivory*, *Farbcodiert*)
  - Würfelbrett-Oberflächen (*Dunkler Filz*, *Nussbaumholz*, *Schiefer*)
  - Schütteln zum Würfeln, Soundeffekte, Haptik, Wurfgeschwindigkeit, App-Design
  - **GitHub Auto-Update**: Prüft GitHub Releases auf neue Versionen und lädt/installiert signierte APKs direkt aus der App

## Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

Für signierte Release-Builds können entweder `~/.android/dice-roller-signing.properties` oder die Umgebungsvariablen `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` und `KEY_PASSWORD` genutzt werden:

```bash
./gradlew testDebugUnitTest assembleRelease
```
