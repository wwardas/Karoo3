# FA Suspension Color – kompilacja i instalacja na Karoo 3

Kompilację robi za Ciebie GitHub (GitHub Actions), za darmo i bez instalowania Android Studio.
Gotowy plik APK trafia na stronę wydań repozytorium, a stamtąd instalujesz go na Karoo przez
aplikację Hammerhead Companion. Linki z GitHuba to jedyne źródło, które Hammerhead oficjalnie
sprawdził dla tej metody.

## Część A – kompilacja na GitHubie (raz, ok. 15 minut)

1. **Załóż konto** na github.com (darmowe), jeśli go nie masz.
2. **Utwórz repozytorium**: przycisk **New** → nazwa `fa-suspension-color` → zaznacz **Public** →
   **Create repository**.
   Repozytorium musi być publiczne: aplikacja Companion pobiera APK bez logowania.
3. **Wgraj pliki**: rozpakuj `fa-suspension-color.zip`. Na stronie pustego repozytorium kliknij
   **uploading an existing file** i przeciągnij **zawartość** folderu `fa-suspension-color`
   (pliki i foldery ze środka, nie sam folder). Na dole kliknij **Commit changes**.
4. **Sprawdź plik kompilacji**: w repozytorium musi być folder `.github/workflows` z plikiem
   `build.yml`. Jeśli go nie ma (przeglądarka czasem pomija foldery zaczynające się od kropki):
   **Add file → Create new file**, w nazwie wpisz `.github/workflows/build.yml`, wklej zawartość
   tego pliku z rozpakowanego ZIP-a i kliknij **Commit changes**.
5. **Poczekaj na kompilację**: zakładka **Actions**. Jeśli GitHub pyta o włączenie Actions,
   zgódź się. Kompilacja „Build APK” trwa ok. 5–8 minut.
   - Zielony znaczek ✅: gotowe, przejdź dalej.
   - Czerwony ❌: kliknij kompilację, potem krok, który się nie udał, skopiuj komunikat błędu
     i wyślij go Claude'owi do poprawki.
6. **Twój link do APK** (zamień `LOGIN` na swoją nazwę użytkownika GitHub):

   `https://github.com/LOGIN/fa-suspension-color/releases/latest/download/fa-suspension-color.apk`

   Ten sam link zawsze wskazuje najnowszą wersję.

## Część B – instalacja na Karoo 3 przez telefon

Wymagania:
- aplikacja **Hammerhead Companion** w wersji 1.36.0+ (Android) lub 1.12.0+ (iPhone),
- Karoo włączony i połączony z **Wi-Fi**,
- telefon z dostępem do internetu.

Kroki:
1. W przeglądarce na telefonie otwórz stronę wydań:
   `https://github.com/LOGIN/fa-suspension-color/releases/latest`
2. **Przytrzymaj palcem** link `fa-suspension-color.apk` i z menu udostępniania wybierz
   **Hammerhead Companion**.
3. W aplikacji pojawi się ekran przesyłania. Na Karoo potwierdź **Install**.

Alternatywa: pobierz plik APK na telefon, przytrzymaj go w menedżerze plików i udostępnij
do Hammerhead Companion.

## Część C – dodanie pola na ekran

1. Na Karoo: **Profile** → wybierz profil (np. MTB) → strona danych → dodaj pole.
2. Kategoria **FA Color** → **FA Widelec + Damper** (lub pojedyncze pola: widelec / amortyzator).
3. Ustaw rozmiar pola. Mała kratka pokazuje ikonę i licznik zmian, większa także nazwę pozycji.

## Część D – jednorazowa kalibracja kolorów

Karoo podaje pozycję zawieszenia jako liczbę, a jej znaczenie (Open / Pedal / Lock) nie jest
opisane w dokumentacji. Rozszerzenie zakłada 0 = Open, 1 = Pedal, 2 = Lock.

1. Obok swojego pola dodaj natywne pole Karoo **Fork Position**.
2. Przełącz Flight Attendant ręcznie przez wszystkie trzy pozycje.
3. Porównaj małą cyfrę w prawym dolnym rogu kratki z napisem w natywnym polu.
4. Jeśli się zgadza: w pliku `app/src/main/kotlin/pl/karoo/fasuspension/extension/SuspensionState.kt`
   zmień `SHOW_RAW_VALUE = true` na `false`. Jeśli nie: popraw tam cyfry w `fromRaw()`.
   Plik możesz edytować bezpośrednio na GitHubie (ikona ołówka) → **Commit changes**.
5. GitHub sam skompiluje nową wersję. Zainstaluj ją tak jak w części B.

## Aktualizacje

Każda zmiana wysłana do repozytorium uruchamia nową kompilację z wyższym numerem wersji.
Wszystkie wersje są podpisane tym samym kluczem (`app/signing/fa-color.jks`), więc instalują
się na poprzedniej bez odinstalowywania. Nie usuwaj ani nie podmieniaj tego pliku.

Klucz i jego hasło są zapisane w publicznym repozytorium. Do prywatnego używania na własnym
Karoo to nie problem. Gdybyś kiedyś chciał rozpowszechniać rozszerzenie, przenieś klucz do
sekretów repozytorium (GitHub → Settings → Secrets).
