# Архитектура: Фотостудия

## 1. Что делает система
Фотостудия бронирует фотосессии для клиентов.

**Основной сценарий:** клиент создаёт запись «фотосессия» → Gateway передаёт запрос в photo-sessions-service → сервис проверяет клиент в clients-service, сохраняет запись в PostgreSQL и отправляет уведомление.

## 2. C4 Level 1 — Context
```mermaid
C4Context
  title Уровень 1. Context — Фотостудия
  Person(user, "Клиент", "Пользуется системой через браузер или приложение")
  System(sys, "Фотостудия", "Фотостудия бронирует фотосессии для клиентов.")
  System_Ext(ext, "Облачное хранилище фото", "Внешняя система для уведомлений")
  Rel(user, sys, "Создаёт и просматривает: фотосессии", "HTTPS")
  Rel(sys, ext, "Отправляет уведомления", "HTTPS")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

## 3. C4 Level 2 — Container
```mermaid
C4Container
  title Уровень 2. Container — Фотостудия
  Person(user, "Клиент")
  System_Boundary(sys, "Фотостудия") {
    Container(gw, "API Gateway", "nginx 1.27", "Единая точка входа: маршруты, лимит, балансировка")
    Container(people, "clients-service", "Java 21, Spring Boot", "Клиенты: CRUD")
    Container(main, "photo-sessions-service", "Spring Boot, 2 экземпляра", "Фотосессии: CRUD, кэш")
    Container(notify, "notify-service", "Java 21, Spring Boot", "Уведомления, пишет в лог")
    ContainerDb(db, "PostgreSQL", "postgres:16", "Таблицы clients и photo_sessions")
    ContainerDb(cache, "Redis", "redis:7", "Кэш списка, TTL 30 с")
  }
  System_Ext(ext, "Облачное хранилище фото")
  Rel(user, gw, "Запросы", "HTTP :8080")
  Rel(gw, people, "/api/clients", "HTTP :8080")
  Rel(gw, main, "/api/photo-sessions", "HTTP :8080")
  Rel(main, people, "Проверяет, что клиент существует", "HTTP :8080")
  Rel(main, notify, "POST /notify", "HTTP :8080")
  Rel(people, db, "SQL", "TCP :5432")
  Rel(main, db, "SQL", "TCP :5432")
  Rel(main, cache, "GET / SET", "TCP :6379")
  Rel(notify, ext, "Уведомление (имитация)", "HTTPS")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

## 4. C4 Level 3 — Component
```mermaid
C4Component
  title Уровень 3. Component — photo-sessions-service
  Container(gw, "API Gateway", "nginx")
  Container_Boundary(api, "photo-sessions-service") {
    Component(ctrl, "PhotoSessionController", "Spring Web", "Маршруты /health и /photo-sessions")
    Component(jdbc, "JdbcTemplate", "Spring JDBC", "SQL-запросы к таблице")
    Component(cachec, "StringRedisTemplate", "Spring Data Redis", "Кэш списка")
    Component(client, "RestClient", "Spring Web", "Вызовы других сервисов")
  }
  ContainerDb(db, "PostgreSQL", "postgres:16")
  ContainerDb(cache, "Redis", "redis:7")
  Container(people, "clients-service", "Spring Boot")
  Container(notify, "notify-service", "Spring Boot")
  Rel(gw, ctrl, "HTTP")
  Rel(ctrl, jdbc, "Читает и пишет")
  Rel(ctrl, cachec, "Проверяет кэш")
  Rel(ctrl, client, "Вызывает")
  Rel(jdbc, db, "SQL")
  Rel(cachec, cache, "GET / SET")
  Rel(client, people, "GET /clients/id")
  Rel(client, notify, "POST /notify")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

## 5. Путь запроса
```mermaid
sequenceDiagram
  actor U as Клиент
  participant G as Gateway (nginx)
  participant M as photo-sessions-service
  participant P as clients-service
  participant D as PostgreSQL
  participant R as Redis
  participant N as notify-service
  U->>G: POST /api/photo-sessions
  G->>M: POST /photo-sessions
  M->>P: GET /clients/1
  P-->>M: 200 (найден)
  M->>D: INSERT INTO photo_sessions
  M->>R: DEL кэш списка
  M->>N: POST /notify
  M-->>G: 201 Created
  G-->>U: 201 + JSON
```

## 6. Роли компонентов
| Компонент | Технология | Роль |
|---|---|---|
| API Gateway | nginx 1.27 | единая точка входа :8080, маршруты, лимит, балансировка |
| clients-service | Java 21, Spring Boot | создаёт, читает, обновляет и удаляет записи клиентов |
| photo-sessions-service | Java 21, Spring Boot | управляет записями на фотосессии, проверяет клиента и отправляет уведомление |
| notify-service | Java 21, Spring Boot | принимает уведомления, сохраняет их в памяти и пишет в журнал |
| PostgreSQL | postgres:16 | хранит таблицы клиентов и фотосессий |
| Redis | redis:7-alpine | хранит список фотосессий на 30 секунд |

## 7. Почему Redis
Список фотосессий можно запрашивать много раз между изменениями. Первый запрос читает PostgreSQL и сохраняет список в Redis на 30 секунд. Повторный запрос в этот период получает список из кэша. Создание, изменение и удаление записи сбрасывают кэш, чтобы следующий запрос получил актуальный список.

## 8. Безопасность

- Файл .env исключён из Git, чтобы пароль базы не попал в репозиторий.
- Права 600 ограничивают чтение и запись .env владельцем файла.
- Порт наружу опубликован только у gateway, поэтому запросы к сервисам идут через него.
- Внутренняя сеть backend изолирует служебные контейнеры от внешней сети.
- Java-сервисы работают от пользователя app с ограниченными правами.
- nginx ограничивает число запросов с одного IP и возвращает 429 при превышении лимита.
- Параметры SQL передаются отдельно от текста запросов, поэтому входные значения обрабатываются как данные.
