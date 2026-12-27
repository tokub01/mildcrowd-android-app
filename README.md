# Mildcrowd für Android

Die native Android-App von [Mildcrowd](https://mildcrowd.com) – werbefrei, chronologisch. Sie baut die iOS-App
(`mildcrowd-ios`) 1:1 nach: gleiche Screens, Abläufe, Texte und Design-Tokens, gegen dieselbe Laravel-API (`/api/v1`).

## Aufbau

| Modul | Inhalt (iOS-Gegenstück) |
| --- | --- |
| `:core` | API-Client (Retrofit/OkHttp, kotlinx.serialization), Fehler, Session, Token im Android Keystore, Formate (MildcrowdCore) |
| `:core-testing` | `StubTransport` und Test-Helfer für alle Module |
| `:design` | Farben, Schriften (Bricolage Grotesque, Manrope), Komponenten, Routen, Navigator, Deep Links (MildcrowdDesign) |
| `:chat-crypto` | Ende-zu-Ende-Krypto, byte-kompatibel mit Web und iOS (MildcrowdChatCrypto) |
| `:realtime` | Reverb-Client (Pusher-Protokoll) (MildcrowdRealtime) |
| `:feature:*` | network, chat, account, live, membership, staff – je API, Repository, ViewModels, Screens |
| `:app` | Activity, Hilt-Graph, Tab-Leiste, Kopfzeile, Sheets, Zuordnung Route → Screen (MildcrowdAppUI) |

Schichten: Compose-UI → ViewModel (Hilt, `StateFlow`) → Repository-Interface → Retrofit-Service → API.
Feature-Module kennen sich nicht; sie treffen sich nur über die Routen in `:design`.

Begriffe und Abkürzungen: [docs/glossary.md](docs/glossary.md).

## Bauen und starten

Voraussetzungen: JDK 21, Android SDK (Platform 37, Build-Tools), ein Emulator (API 35/36).

```bash
./gradlew :app:installDebug
```

- **debug** spricht mit dem lokalen Sail-Backend auf dem Mac (`http://10.0.2.2`, Reverb ebenfalls über `10.0.2.2`).
  Für ein echtes Gerät die LAN-Adresse in `secrets.properties` setzen (siehe `secrets.properties.example`).
- **staging** spricht mit `staging.mildcrowd.com`; das Gate-Passwort kommt aus `secrets.properties` oder der
  Umgebungsvariable `MILDCROWD_GATE_KEY` und wird nie committet.
- **staging** und **play** (Google-Play-Test) melden Abstürze und unerwartete Fehler an den Staging-Server
  (`core/diagnostics/ClientErrors`, `POST /api/v1/client-errors`): Typ, Meldung, Stacktrace, App-/Android-Version und
  Gerätemodell, kein Konto und kein Inhalt. Sie stehen in Admin → Fehler („Android-App“) und in Nightwatch. Ein
  Absturz wird beim nächsten Start gesendet. Beide Builds werden wie release verkleinert, aber nicht umbenannt
  (`proguard-test-builds.pro`), damit die Stacktraces ohne Mapping lesbar sind. Der release-Build meldet nichts.
- **release** spricht mit `mildcrowd.com` (ohne Gate-Schlüssel) und ist der Build für den Store. Jeder Push auf
  `main` lädt ihn signiert als Entwurf in den geschlossenen Test („alpha“, `.github/workflows/play-release.yml`); erst
  wer den Entwurf in der Play Console weiterschickt, gibt ihn in die Prüfung und an Tester oder den Store.

## Prüfen

```bash
./gradlew ktlintCheck detekt :app:lintDebug test
./gradlew connectedDebugAndroidTest
```

`test` enthält die Unit-Tests und die Compose-UI-Tests unter Robolectric; `connectedDebugAndroidTest` läuft auf
einem Emulator. Die CI (`.github/workflows/ci.yml`) macht beides.

## Push und Google Play

- **Push (FCM):** Das Backend stellt Android-Hinweise über Firebase Cloud Messaging zu (`App\Support\Notifications\Fcm`,
  Dienstkonto `MILDCROWD_FCM_CREDENTIALS`). Der Build bindet Firebase nur ein, wenn `app/google-services.json` liegt (lokal
  kopiert, in CI aus dem Secret `GOOGLE_SERVICES_JSON_B64`); ohne die Datei baut die App ohne Push.
- **Google Play Billing:** Die App verkauft die Mitgliedschaft als Play-Abo (gleiche Stufen und Preise wie Web und iOS,
  `PlayProducts.kt`). Der Server prüft und bestätigt jeden Kauf bei Google (`GooglePurchaseController`,
  `docs/mildcrowd-membership.md` „Google Play“) – nur, solange dort `MILDCROWD_GOOGLE_PLAY` an ist; sonst zeigt der Checkout,
  dass Mitgliedschaften in der App gerade nicht abgeschlossen werden können. Vor dem Start
  (`MILDCROWD_CHECKOUT_ENABLED=false`) sagt er stattdessen, dass man ab dem Start Mitglied werden kann. Nennt Google keine
  Abos, fragt der Checkout beim nächsten Öffnen der App neu, und die Testversionen melden Googles Antwort an den
  Staging-Server (Admin → Fehler, „Android-App“).
