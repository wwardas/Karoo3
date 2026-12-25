# FA Suspension Color – rozszerzenie Karoo

Pole danych dla Hammerhead Karoo, które pokazuje pozycję RockShox Flight Attendant kolorem:

| Pozycja | Kolor |
|---|---|
| OPEN | 🟩 zielony |
| PEDAL | 🟧 pomarańczowy |
| LOCK (close) | 🟥 czerwony |
| brak danych / nieznana wartość | ⬛ szary (`--` / `?`) |

Pola:

- **FA Widelec + Damper** (główne): wzorowane na natywnym polu Karoo z liczbą zmian pozycji.
  Dwie kolorowe kratki obok siebie (w wąskim, wysokim polu: jedna nad drugą). W każdej:
  ikona widelca lub dampera, liczba zmian pozycji w tym treningu, a w większym polu
  również nazwa pozycji. Kolor kratki = aktualna pozycja.
- **FA Widelec (kolor)** i **FA Amortyzator (kolor)**: pojedyncze, całe pole w kolorze.

Rozszerzenie nie łączy się samo z AXS: Karoo paruje się z Flight Attendant, a pola czytają
natywne strumienie z karoo-ext (od wersji 1.1.8):
`SUSPENSION_STATE_FRONT/REAR` (pozycja) i `SUSPENSION_STATE_COUNT_FRONT/REAR` (liczba zmian).

![Podgląd](docs/panel_preview.png)

## Struktura

```
app/src/main/
├── AndroidManifest.xml                 usługa rozszerzenia (intent-filter KAROO_EXTENSION)
├── res/xml/extension_info.xml          definicje pól (graphical="true")
└── kotlin/pl/karoo/fasuspension/
    ├── MainActivity.kt                 pusty ekran aplikacji
    └── extension/
        ├── FaSuspensionExtension.kt    KarooExtension: rejestruje 2 pola
        ├── SuspensionPanelDataType.kt  pole łączone: 2 kratki + ikony + liczniki zmian
        ├── SuspensionColorDataType.kt  pojedyncze pole: odczyt strumienia + kolorowe tło
        └── SuspensionState.kt          mapowanie liczba → OPEN/PEDAL/LOCK i kolory
```

## 1. Budowanie

Wymagane: Android Studio (lub JDK 17 + Android SDK 34).

karoo-ext jest w GitHub Packages, który zawsze wymaga logowania (nawet dla publicznych paczek).
Utwórz na GitHubie *Personal access token (classic)* z uprawnieniem `read:packages` i dopisz
do `local.properties` albo `~/.gradle/gradle.properties`:

```
gpr.user=TWOJ_LOGIN_GITHUB
gpr.key=ghp_xxxxxxxxxxxxxxxx
```

Potem:

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## 2. Instalacja na Karoo 3 (sideload)

1. Na Karoo włącz opcje deweloperskie i debugowanie USB (dokładna ścieżka w menu zależy od
   wersji oprogramowania, sprawdź w pomocy Hammerhead). Podłącz kablem USB-C.
2. `adb install -r app/build/outputs/apk/debug/app-debug.apk`

Alternatywa bez kabla: wrzuć APK na GitHub Releases i udostępnij link do pliku z telefonu
do aplikacji Hammerhead Companion (instaluje APK na Karoo).

## 3. Dodanie pola

Profile → wybierz profil → strona danych → dodaj pole → kategoria **FA Color** →
**FA Widelec + Damper**. Układ dopasowuje się do rozmiaru pola: w małym są ikona i licznik,
w większym dochodzi nazwa pozycji. W edytorze strony widać przykładowy podgląd.
Ikony widelca i dampera (`res/drawable/ic_fork.xml`, `ic_shock.xml`) to jednokolorowe sylwetki
wektorowe wygenerowane z Twoich zdjęć (bez logotypów i napisów). Mają proporcje wąskie i wysokie,
zapisane w obiekcie `Icons` w `SuspensionPanelDataType.kt`: jeśli podmienisz grafikę, popraw tam `aspect`.

## 4. ⚠️ Kalibracja mapowania (jednorazowo)

SDK zwraca pozycję jako liczbę całkowitą, ale **nie dokumentuje**, która liczba to Open,
Pedal i Lock. W `SuspensionState.kt` przyjęto `0 = OPEN, 1 = PEDAL, 2 = LOCK`.

Żeby to sprawdzić:
1. Obok swojego pola dodaj natywne pole Karoo **Fork Position**.
2. Przełącz FA ręcznie (Manual Mode) przez wszystkie trzy pozycje.
3. W prawym dolnym rogu swojego pola widać surową liczbę. Porównaj ją z natywnym polem.
   (w polu łączonym: mała cyfra w prawym dolnym rogu każdej kratki).
4. Jeśli trzeba, popraw cyfry w `SuspensionState.fromRaw()`, potem ustaw
   `SHOW_RAW_VALUE = false` i zbuduj ponownie.

Logi: `adb logcat -s FaColor`

## Uwagi techniczne

- `ViewEmitter.updateView()` w SDK **odrzuca** aktualizacje częstsze niż ok. 1 Hz. FA zmienia
  pozycję bardzo szybko, więc widok rysuje się maksymalnie raz na sekundę, zawsze z
  najnowszą wartością (`MutableStateFlow` + `delay`). Kolor może więc spóźniać się do ~1 s.
- Przy *split states* widelec i amortyzator mogą być w różnych pozycjach: wtedy dodaj oba pola.
- Karoo ma też natywne pole Fork/Rear Shock Position w stylu „Color”. To rozszerzenie daje
  własne kolory, napis i kontrolę nad wyglądem.
