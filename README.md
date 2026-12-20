# Фотостудия

Фотостудия бронирует фотосессии для клиентов.

Автор: Мирзебалаев Абдурахман Асаналиевич, группа 3П3.24

## Состав системы
- gateway — nginx, единственный вход :8080
- clients-service — клиенты, CRUD
- photo-sessions-service — фотосессии, CRUD, кэш Redis, вызывает другие сервисы
- notify-service — уведомления в лог
- PostgreSQL 16 (volume db_data), Redis 7

## Запуск
cp .env.example .env    # и заполнить значения
docker compose up -d --build
docker compose ps

## Проверка
curl http://localhost:8080/api/clients
curl http://localhost:8080/api/photo-sessions
curl http://localhost:8080/api/notifications
./scripts/check.sh

## Документация
Схемы C4 — docs/architecture.md, картинки — docs/*.png, конфликт — git-conflict.md.
Образы: muchachos228/photostudio-clients:1.0, muchachos228/photostudio-photo-sessions:1.0, muchachos228/photostudio-notify:1.0

## Портфолио
- [Паспорт проекта](portfolio/Pasport_proekta_Mirzebalaev.pdf)
- [Презентация](portfolio/Prezentatsiya_Mirzebalaev.pdf)
- [Отчёт со скриншотами](portfolio/Otchet_Mirzebalaev.pdf)
