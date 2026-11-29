# Dwa Domki

Mobilna aplikacja webowa po polsku do obsługi domków na wynajem. Początkowo są dwa kalendarze. Kolejne można dodać przyciskiem „＋ Kalendarz”.

## Przeglądarka

Uruchom `python3 -m http.server 8000 --directory dist` i otwórz `http://localhost:8000`. Produkcyjny hosting powinien udostępniać katalog `dist/` przez HTTPS. Na telefonie otwórz adres aplikacji i użyj polecenia „Dodaj do ekranu początkowego” lub „Zainstaluj aplikację”, jeżeli przeglądarka je oferuje.

## Android

Podpisany instalator APK obsługuje Androida 11 lub nowszego. Aplikacja dołącza te same pliki interfejsu co wersja przeglądarkowa i działa offline. Dane można przenosić między wersjami za pomocą kopii JSON w ustawieniach.

Budowa wymaga JDK 21, Android SDK Platform 35, Build Tools 35.0.0 oraz polecenia `zip`. Po ustawieniu `JAVA_HOME` i `ANDROID_HOME` uruchom `android/build.sh ŚCIEŻKA_DO_KLUCZA ALIAS PLIK_APK`. Nowy APK z tym samym identyfikatorem aplikacji i tym samym kluczem podpisującym może zaktualizować poprzednią instalację, zachowując jej dane. Dla kolejnego wydania zwiększ `versionCode` w manifeście Androida.

## Dane i aktualizacje

Dane znajdują się w pamięci lokalnej przeglądarki i są przypisane do adresu witryny. W ustawieniach można pobrać kopię JSON lub wczytać ją na innym urządzeniu. Kopia może zawierać dane gości i powinna być przechowywana prywatnie.

Dzień wyjazdu nie zajmuje noclegu. Kalendarze mają niezależną dostępność i osobne zadania.

Źródła są wersjonowane w Git. Aby wydać aktualizację, zapisz zmiany w commicie i opublikuj nową wersję katalogu `dist/` pod tym samym adresem. Jeśli zmienia się zawartość aplikacji, zmień również nazwę cache w `dist/sw.js`, żeby odświeżyć pliki dostępne offline. Zachowaj klucz pamięci lokalnej lub zapewnij migrację, aby aktualizacja zachowała dane.

## Cloudflare Pages

Połącz repozytorium GitHub w **Workers & Pages → Create application → Pages → Connect to Git**. Wybierz gałąź produkcyjną `main`, ustaw **Framework preset** na **None**, pozostaw pole **Build command** puste i wpisz `dist` jako **Build output directory**. Kolejne zmiany wysłane do `main` uruchomią wdrożenie.

Jeśli przenosisz aplikację na adres Cloudflare, wyeksportuj kopię danych z poprzedniego adresu i wczytaj ją w ustawieniach na nowym adresie. Przeglądarka przechowuje dane osobno dla każdego adresu.

## Tryb offline i aktualizacje

Wersja przeglądarkowa zapisuje pliki aplikacji przy pierwszym otwarciu online. Po ponownym otwarciu lub odzyskaniu połączenia sprawdza aktualizacje i pokazuje przycisk **Odśwież aplikację**, gdy nowsza wersja jest gotowa. Przy zmianie plików interfejsu zwiększ numer cache w `dist/sw.js`.

Android otwiera lokalne pliki z APK. Przy otwarciu aplikacji i po odzyskaniu internetu sprawdza `dist/android-version.json` w publicznym repozytorium. Jeśli dostępne jest nowsze wydanie, proponuje pobranie instalatora. Przy wydaniu zaktualizuj wersję w manifeście Androida i w pliku JSON, a podpisany APK o nazwie `dwa-domki-WERSJA.apk` umieść w `dist/`. Zaktualizuj też link w ustawieniach wersji webowej oraz wpis w `dist/_headers`. Publikuj te zmiany razem na `main`.
