# Macro's

Kleine Android-macroapp (APK) voor eigen gebruik. Schakelt Bluetooth en wifi zonder hulpapp en voert macro's uit:
**ALS** (trigger) · **EN** (voorwaarden) · **DAN** (acties).

## Installeren
1. Installeer **Macros.apk** (vraag Terry om het bestand, of zet het `.b64`-bestand om met `base64 -d release/Macros.apk.b64 > Macros.apk`).
2. Blokkeert Play Protect? Play Store → profiel → Play Protect → tandwiel → scannen uit (of "Toch installeren").
3. Open de app → **Instellen**: batterijoptimalisatie uit, "Weergeven over andere apps" aan.
   Grijs? App-info → ⋮ → "Beperkte instellingen toestaan".

Updates komen daarna vanzelf: de app checkt `version.json` en vraagt of je wilt bijwerken.

## Mogelijkheden
- **Triggers:** Bluetooth-apparaat verbonden/ontkoppeld (met vertraging), Bluetooth aan/uit, oortjes, wifi-netwerk, locatiegebied, tijdstip, opladen, accu onder X%, scherm, opstarten, inkomend gesprek, melding van app, NFC-sticker, handmatig (tegel/widget/snelkoppeling).
- **Voorwaarden:** Bluetooth aan/uit, apparaat verbonden, wifi-netwerk, lader, accuniveau, tijdvenster.
- **Acties:** Bluetooth, wifi, app openen, media, volume, Niet storen, belmodus, helderheid, scherm-timeout, zaklamp, melding, uitspreken, sms, HTTP-verzoek, wachten.

## Waarom targetSdk 28?
Android staat Bluetooth/wifi schakelen alleen nog toe voor apps die voor een oudere Android-versie gebouwd zijn. Daarom target deze app SDK 28. Android kan bij installatie melden dat de app "voor een oudere versie" is; dat is verwacht.

## Bouwen
Zonder Gradle: `aapt`, `javac`, `dx` en `apksigner` (zie `build.sh`). Nieuwe versie uitbrengen: verhoog `versionCode`/`versionName` in `AndroidManifest.xml` en draai `./release.sh "wat is er nieuw"` en push. De APK staat als base64-tekst in `release/Macros.apk.b64`; de app downloadt en decodeert die zelf.
De signeersleutel (`keystore.jks`) staat bewust **niet** in deze repository; updates moeten met dezelfde sleutel gesigneerd zijn.
