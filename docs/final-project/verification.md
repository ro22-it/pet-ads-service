# Проверка финального проекта

Проверено 27.11.2026 на macOS с Docker Engine 29.9.3, Docker Compose 5.7.0 и Colima.

## Сборка и контейнеры

Все три Java-образа успешно собраны из исходников `api`, `catalog` и `favorites`. После запуска `docker compose ps` показал шесть сервисов:

| Контейнер | Статус при проверке |
|---|---|
| `pet-ads-animals-api` | Up |
| `pet-ads-catalog-api` | Up |
| `pet-ads-favorites-api` | Up |
| `pet-ads-gateway` | Up, порт `0.0.0.0:8080->80/tcp` |
| `pet-ads-db` | Up (healthy) |
| `pet-ads-redis` | Up (healthy) |

## HTTP-сценарий

Запросы отправлялись через Gateway на `localhost:8080`:

| Запрос | Результат |
|---|---|
| `GET /health` | `200 OK`, `{"status":"UP"}` |
| `GET /animals` | `200 OK`, список из четырёх объявлений |
| `GET /catalog?type=cat` | `200 OK`, три объявления с `type=cat` |
| `POST /favorites` с `{"userId":1001,"animalId":1}` | `201 Created` |
| `GET /favorites?userId=1001` | `200 OK`, `[ {"id":1,"animalId":1} ]` |

## Сохранность данных

После `docker compose restart db` PostgreSQL снова перешёл в `healthy`. Повторные запросы подтвердили, что четыре объявления и избранное пользователя `1001` остались в базе. Том не удалялся; `docker compose down -v` не выполнялся.

В логах Gateway видны запросы к API и успешные HTTP-коды. Проверку можно повторить командами из корневого `README.md` и раздела «Демонстрация» выше.

## Подключение frontend

28.11.2026 Gateway пересоздан с монтированием `frontend/` и конфигурацией раздачи статических файлов. После запуска `bash scripts/run-macos.sh` команда `docker compose ps` показала все шесть сервисов в состоянии `Up`; PostgreSQL и Redis — `healthy`.

Через опубликованный Gateway проверены `GET /` (страница Pet Ads Service), `GET /js/api.js`, `GET /js/app.js`, `GET /health` (`200 OK`, `{"status":"UP"}`), `GET /catalog` (четыре объявления) и `GET /favorites?userId=1001` (`200 OK`, пустой список для демо-пользователя). Frontend и API доступны через один адрес `http://localhost:8080`.

## Примечание о BuildKit

BuildKit попросил разрешить чтение build-контекстов. В этой проверочной среде путь к папке содержит Unicode-символ с двумя нормализациями, поэтому образы собирались из временных копий тех же исходников в `/tmp/pet-ads-build-contexts`; проверка файловых прав BuildKit не отключалась. Для повторного запуска на Mac используй `bash scripts/run-macos.sh` (Docker Desktop) или `colima start` и `DOCKER_CONTEXT=colima bash scripts/run-macos.sh` (Colima). Скрипт использует временные build-контексты и разрешает BuildKit читать только их.
