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
skinparam defaultFontName Arial
skinparam defaultFontSize 12
skinparam ActivityBackgroundColor #FFFFFF
skinparam ActivityBorderColor #444444
skinparam ArrowColor #444444
skinparam SwimlaneTitleFontStyle bold
title POST /api/v1/matches/submit

|Frontend SPA (Client)|
start
:Капітан заповнює форму
і натискає Submit;
:Бере href і метод з
_links.submit_match ростеру;
:POST /api/v1/matches/submit
Authorization: Bearer <JWT>;

|match-analytics-service|
if ([є заголовок Bearer?]) then (ні)
  :401 Unauthorized;
  |Frontend SPA (Client)|
  :Картка помилки;
  stop
else (так)
endif
|match-analytics-service|
if ([статистика коректна\n(kills, deaths, ACS >= 0)?]) then (ні)
  :400 Bad Request
  (DomainException);
  |Frontend SPA (Client)|
  :Картка помилки;
  stop
else (так)
endif
|match-analytics-service|
:GET /api/v1/rosters/{id}
(з тим самим токеном);

|roster-service|
if ([JWT валідний?]) then (ні)
  :401 INVALID_TOKEN;
  |match-analytics-service|
  :400 Bad Request
  (Could not verify roster);
  |Frontend SPA (Client)|
  :Картка помилки;
  stop
else (так)
endif
|roster-service|
:Завантажити Roster
з roster_db;

|match-analytics-service|
if ([статус ростеру]) then (ARCHIVED)
  :409 Conflict
  (матч уже відправлено);
  |Frontend SPA (Client)|
  :Картка "Match Already Submitted";
  stop
elseif () then (DRAFT або 404)
  :400 Bad Request
  (ростер не LOCKED);
  |Frontend SPA (Client)|
  :Картка помилки;
  stop
else (LOCKED)
endif

|match-analytics-service|
:POST /internal/v1/calculate-rating
{isWin, roundMargin, kills, ...};

|rank-calculator-service|
:RatingPolicy рахує
deltaRR і tierStatus;
:200 {deltaRR, tierStatus};

|match-analytics-service|
:Match.record(...);
:POST /api/v1/rosters/{id}/archive;

|roster-service|
if ([ростер ще не ARCHIVED?]) then (так)
  :LOCKED -> ARCHIVED,
  204 No Content;
else (ні)
  :409 ROSTER_ALREADY_ARCHIVED;
  |match-analytics-service|
  :409 Conflict;
  |Frontend SPA (Client)|
  :Картка "Match Already Submitted";
  stop
endif

|analytics_db|
:BEGIN
INSERT matches
INSERT match_players;

|match-analytics-service|
if ([транзакція закомічена?]) then (ні)
  |roster-service|
  :POST /api/v1/rosters/{id}/unarchive
  (компенсуючий відкат);
  |match-analytics-service|
  :500 Internal Server Error;
  |Frontend SPA (Client)|
  :Картка помилки;
  stop
else (так)
  |analytics_db|
  :COMMIT;
endif

|match-analytics-service|
:200 {matchId, deltaRR, tierStatus};

|Frontend SPA (Client)|
:Показує +/- RR;
:Re-GET /api/v1/rosters/{id};

|roster-service|
:status ARCHIVED,
_links: self, unarchive;

|Frontend SPA (Client)|
:Перемальовує кнопки за _links;
stop
@enduml
```
