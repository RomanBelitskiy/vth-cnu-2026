# POST /matches/submit: діаграма діяльності

Наскрізний сценарій відправки результату матчу з доріжками відповідальності:
Frontend SPA, match-analytics-service, roster-service, rank-calculator-service та analytics_db.
Діаграма відповідає коду після рефакторингу з Лаби 1 (`MatchApplicationService`).

![Activity diagram](01-matches-submit.png)

## Розгалуження

| Умова | Де перевіряється | Відповідь клієнту |
|---|---|---|
| немає `Authorization: Bearer ...` | `MatchController` | 401 Unauthorized |
| від'ємні kills/deaths/assists/ACS | `PlayerStats` (домен) | 400 Bad Request |
| токен не пройшов `JwtAuthenticationFilter` у roster-service | roster-service повертає 401, match-analytics не може перевірити ростер | 400 Bad Request |
| ростер ARCHIVED | `MatchApplicationService.ensureRosterIsLocked` | 409 Conflict |
| ростер DRAFT або не знайдений | там само | 400 Bad Request |
| ростер LOCKED | там само | далі за сценарієм |
| `archive` повернув 409 (гонка двох запитів) | `archiveRoster` | 409 Conflict |
| збій запису в analytics_db | `matchRepository.save` | `unarchive` ростеру, потім 500 |

403 у цьому сценарії не виникає: архівація ростеру не перевіряє роль капітана, а сам
`/matches/submit` не дивиться на роль. 403 є в інших діях roster-service
(lock, unlock, transfer captain), коли їх викликає не капітан.

Архівація йде **до** запису в БД. Якщо архівація не вдалася, матч не зберігається взагалі.
Якщо ж не вдався запис, ростер виводиться з архіву через `unarchive` (у поточному коді він повертається в DRAFT, а не в LOCKED, тож капітану доведеться зафіксувати склад ще раз). Це спрощена сага
з оркестрацією, де match-analytics-service виступає оркестратором.

## Код діаграми (PlantUML)

```plantuml
@startuml 01-matches-submit
skinparam defaultFontName "Times New Roman"
skinparam defaultFontSize 14
skinparam monochrome true
skinparam shadowing false
skinparam BackgroundColor #FFFFFF
skinparam ActivityBackgroundColor #FFFFFF
skinparam ActivityDiamondBackgroundColor #FFFFFF
skinparam NoteBackgroundColor #FFFFFF
skinparam ActivityBorderColor #000000
skinparam ArrowColor #000000
skinparam SwimlaneTitleFontStyle bold
skinparam SwimlaneTitleFontSize 14
title POST /api/v1/matches/submit

|Frontend SPA (Client)|
start
:Капітан натискає Submit;
:POST за _links.submit_match
Authorization: Bearer <JWT>;
note right
  На будь-яку відповідь 4xx/5xx
  SPA показує картку помилки
end note

|match-analytics-service|
if ([є Bearer-токен?]) then (ні)
  :401 Unauthorized;
  stop
else (так)
endif
if ([kills, deaths, ACS >= 0?]) then (ні)
  :400 Bad Request
  (DomainException);
  stop
else (так)
endif
:GET /api/v1/rosters/{id};

|roster-service|
if ([JWT валідний?]) then (ні)
  :401 INVALID_TOKEN,
  match-analytics → 400;
  stop
else (так)
endif
:Roster з roster_db;

|match-analytics-service|
if ([ростер ARCHIVED?]) then (так)
  :409 Conflict;
  stop
elseif ([ростер LOCKED?]) then (ні)
  :400 Bad Request
  (DRAFT або 404);
  stop
else (так)
endif
:POST /internal/v1/calculate-rating;

|rank-calculator-service|
:RatingPolicy:
deltaRR, tierStatus;

|match-analytics-service|
:POST /api/v1/rosters/{id}/archive;

|roster-service|
if ([ростер ще не ARCHIVED?]) then (ні)
  :409 ROSTER_ALREADY_ARCHIVED,
  match-analytics → 409;
  stop
else (так)
endif
:LOCKED → ARCHIVED (204);

|analytics_db|
:INSERT matches, match_players
(одна транзакція);

|match-analytics-service|
if ([commit успішний?]) then (ні)
  :Відкат архівації;
  |roster-service|
  :POST .../unarchive
  (компенсація);
  |match-analytics-service|
  :500 Internal Server Error;
  stop
else (так)
endif
:200 {matchId, deltaRR, tierStatus};

|Frontend SPA (Client)|
:Показує ±RR;
:Re-GET ростеру,
кнопки за новими _links;
stop
@enduml
```
