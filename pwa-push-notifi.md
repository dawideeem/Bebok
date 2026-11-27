# PWA / Web Push — stan prac

## Status

Web Push jest zaimplementowany, ale nie został potwierdzony end-to-end. Na razie nie wysyłamy testowych powiadomień. Blokuje nas instalacja Angular Service Workera w obecnym lokalnym trybie uruchomienia.

## Co już zrobiono

- Dodano manifest PWA, ikony i konfigurację Angular Service Workera.
- Rejestracja Service Workera jest włączona dla konfiguracji produkcyjnej, a wyłączona w zwykłym trybie developerskim. Lokalny test PWA wymaga uruchomienia:
  ```powershell
  cd frontend
  npm start -- --configuration production
  ```
- Frontend obsługuje włączanie i wyłączanie Web Push oraz zapisywanie subskrypcji urządzenia.
- Backend udostępnia konfigurację VAPID i API do zarządzania subskrypcjami przypisanymi do zalogowanego użytkownika.
- Backend wysyła powiadomienie po zatwierdzeniu nowej wiadomości. Treść wiadomości nie jest umieszczana w powiadomieniu; kliknięcie ma otwierać właściwą rozmowę.
- Lokalne klucze VAPID zostały zapisane w zmiennych środowiskowych Windows dla użytkownika. Nie są zapisane w repozytorium i nie należy ich publikować. Ta sama para kluczy musi być zachowana po restarcie backendu.
- Dodano ograniczone oczekiwanie na aktywację Service Workera, aby frontend nie czekał bez końca.

Główne miejsca implementacji: [frontend/src/app/app.config.ts](frontend/src/app/app.config.ts), [frontend/src/app/push-notification.service.ts](frontend/src/app/push-notification.service.ts), [frontend/ngsw-config.json](frontend/ngsw-config.json) oraz backendowy [WebPushService.java](backend/src/main/java/com/socialapp/notifications/WebPushService.java).

## Gdzie prace się zatrzymały

Przy uruchomieniu `ng serve --configuration production`:

- `/ngsw-worker.js`, `/ngsw.json`, manifest i ikony odpowiadają HTTP 200.
- Wygenerowany `ngsw.json` zawiera jednak `/index.csr.html` na liście zasobów do pobrania przy instalacji.
- Ten sam serwer zwraca dla `/index.csr.html` HTTP 404. Plik istnieje w wyniku produkcyjnego builda, ale nie jest wystawiany przez użyty serwer developerski.
- W przeglądarce pojawia się rejestracja bez aktywnego workera; `navigator.serviceWorker.ready` nie kończy oczekiwania, a strona nie zostaje przejęta przez Service Workera.
- Uprawnienie do powiadomień w testowanej przeglądarce ma stan `denied`. Nie zmieniano go automatycznie.

W konsekwencji nie potwierdzono aktywacji workera, zapisania subskrypcji z przeglądarki ani rzeczywistej dostawy powiadomienia na urządzenie. Nie wysłano testowego push.

## Do rozstrzygnięcia i zrobienia

1. Sprawdzić, czy brak `/index.csr.html` dotyczy tylko `ng serve`, czy również serwera SSR używanego do uruchomienia produkcyjnej aplikacji.
2. Wybrać i wdrożyć właściwe rozwiązanie dla SSR: udostępnić zasób pod adresem oczekiwanym przez manifest albo skorygować konfigurację generowania/cache Service Workera tak, by instalacja nie kończyła się błędem.
3. Ponownie uruchomić frontend i sprawdzić, czy rejestracja ma aktywnego workera oraz czy UI udostępnia konfigurację push.
4. Po udzieleniu zgody na powiadomienia przez użytkownika zweryfikować zapis subskrypcji na backendzie.
5. Przetestować wiadomość przy zamkniętej lub działającej w tle aplikacji oraz kliknięcie powiadomienia prowadzące do właściwej rozmowy. Test na telefonie wymaga obsługiwanej przeglądarki; wdrożenie poza localhost wymaga HTTPS.
6. Po kolejnych zmianach ponownie uruchomić testy i produkcyjny build frontendu. Wcześniejsza weryfikacja frontendu zakończyła się wynikiem 27/27 testów i poprawnym buildem, ale odnotowano ostrzeżenie o przekroczeniu budżetu początkowego bundla.

## Ważne pliki i ustawienia

- [frontend/src/environments/environment.ts](frontend/src/environments/environment.ts) — Service Worker wyłączony w development.
- [frontend/src/environments/environment.production.ts](frontend/src/environments/environment.production.ts) — Service Worker włączony w produkcji.
- [frontend/angular.json](frontend/angular.json) — podmiana konfiguracji środowiska i generowanie `ngsw.json`.
- [README.md](README.md) — lokalne uruchomienie PWA i wymagania VAPID.

