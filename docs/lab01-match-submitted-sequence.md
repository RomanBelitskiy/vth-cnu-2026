# Lab 1, крок 03. Сценарій MatchSubmitted

Ланцюжок викликів при відправці результату матчу (`POST /api/v1/matches/submit`).
Діаграма відповідає коду `MatchController.submitMatch` до рефакторингу (і `MatchApplicationService.submitMatch` після нього).

![sequence](lab01-match-submitted-sequence.png)

```mermaid
sequenceDiagram
    autonumber
    actor C as Капітан (браузер)
    participant SPA as Web SPA (Vite)
    participant MA as match-analytics-service :8081
    participant RS as roster-service :8080
    participant RC as rank-calculator-service :8082
    participant DB as analytics_db

    C->>SPA: заповнює форму матчу, Submit
    SPA->>MA: POST /api/v1/matches/submit (href з _links.submit_match, Bearer JWT)
    alt немає Bearer токена
        MA-->>SPA: 401 Unauthorized
    end
    MA->>RS: GET /api/v1/rosters/{id} (Authorization)
    RS-->>MA: 200 {status, ...}
    alt status = ARCHIVED
        MA-->>SPA: 409 Conflict (матч уже відправлено)
    else status != LOCKED або ростер не знайдено
        MA-->>SPA: 400 Bad Request
    end
    MA->>RC: POST /internal/v1/calculate-rating {isWin, kills, deaths, ...}
    RC-->>MA: 200 {deltaRR, tierStatus}
    MA->>RS: POST /api/v1/rosters/{id}/archive
    RS-->>MA: 204 No Content (LOCKED -> ARCHIVED)
    MA->>DB: INSERT matches, match_players (одна транзакція)
    alt помилка запису в БД
        MA->>RS: POST /api/v1/rosters/{id}/unarchive (компенсація)
        MA-->>SPA: 500 Internal Server Error
    else успіх
        DB-->>MA: commit
        MA-->>SPA: 200 {matchId, deltaRR, tierStatus}
    end
    SPA->>RS: GET /api/v1/rosters/{id} (Re-GET)
    RS-->>SPA: status ARCHIVED, _links: self, unarchive
```

## Ролі сервісів

- **Web SPA** нічого не знає про адресу аналітики: URL і метод бере з `_links.submit_match`, який повертає roster-service лише для ростера в стані LOCKED.
- **match-analytics-service** тут оркестратор: перевіряє токен, питає стан ростеру, рахує рейтинг через rank-calculator, архівує ростер і тільки потім зберігає матч. Якщо запис у БД падає, викликає `unarchive` як компенсуючу дію (спрощена сага з оркестрацією).
- **roster-service** володіє станом ростеру (DRAFT -> LOCKED -> ARCHIVED) і не дає заархівувати ростер двічі (`ROSTER_ALREADY_ARCHIVED` -> 409).
- **rank-calculator-service** без стану і без БД: отримує статистику гравця і повертає `deltaRR` та `tierStatus`.
- **analytics_db** зберігає матч і статистику гравця; до неї має доступ тільки match-analytics-service.
