# Pet Ads Service — сервис объявлений о животных

Учебный проект по дисциплине «Введение в DevSecOps».

Сервис хранит объявления о животных, которых отдают даром или продают.
Пользователь может посмотреть список объявлений, добавить своё и снять его,
когда животное нашло дом.

Итоговый вариант проверен в Docker Compose: Nginx Gateway, Animals API, Catalog API, Favorites API, PostgreSQL и Redis. Вывод контейнеров и HTTP-сценарий: [docs/final-project/verification.md](docs/final-project/verification.md).

## Запуск

На Mac скрипт собирает Java-образы с узкими BuildKit-разрешениями и поднимает Compose:

```bash
# Docker Desktop
bash scripts/run-macos.sh

# Colima
colima start
DOCKER_CONTEXT=colima bash scripts/run-macos.sh
```

Затем проверь API:

```bash
docker compose ps
curl http://localhost:8080/health
curl http://localhost:8080/animals
curl 'http://localhost:8080/catalog?type=cat'
curl -X POST http://localhost:8080/favorites -H 'Content-Type: application/json' -d '{"userId":1,"animalId":1}'
curl 'http://localhost:8080/favorites?userId=1'
```

Скрипт находится в [scripts/run-macos.sh](scripts/run-macos.sh); он создаёт временные копии build-контекстов в `/tmp`, не отключая проверки BuildKit. После успешной сборки можно пользоваться обычными командами `docker compose ps`, `docker compose logs` и `docker compose down`.

Состав `docker-compose.yml`:
| Сервис | Образ | Что делает |
|--------|-------|------------|
| `gateway` | `nginx:1.27-alpine` | единственная внешняя точка входа на порту 8080; маршрутизирует запросы к трём API |
| `animals-api` | сборка из `./api` | создание, изменение, удаление и получение объявлений |
| `catalog-api` | сборка из `./catalog` | чтение и фильтрация каталога; кэширование ответов в Redis на 60 секунд |
| `favorites-api` | сборка из `./favorites` | добавление, просмотр и удаление избранных объявлений |
| `db` | `postgres:16` | основное хранилище объявлений в базе `app`, данные в томе `db_data` |
| `redis` | `redis:7-alpine` | кэш каталога; при недоступности Redis сервис читает данные из PostgreSQL |

- `environment` — параметры базы и подключения микросервисов;
- `depends_on` с `condition: service_healthy` — API стартует только после того, как `pg_isready` подтвердил готовность базы;
- том `db_data` хранит данные вне контейнера, поэтому они переживают `docker compose down` → `up`
  (удаляются только при `docker compose down -v`).

### Примеры запросов
```bash
# список и фильтр
curl http://localhost:8080/animals
curl http://localhost:8080/catalog
curl "http://localhost:8080/animals?type=cat"

# создать
curl -X POST http://localhost:8080/animals -H "Content-Type: application/json" \
  -d '{"name":"Мурка","type":"cat","breed":"Сиамская","age":3,"price":0}'

# получить, изменить, удалить
curl http://localhost:8080/animals/5
curl -X PUT http://localhost:8080/animals/5 -H "Content-Type: application/json" \
  -d '{"name":"Мурка","type":"cat","breed":"Сиамская","age":3,"price":1500}'
curl -X DELETE http://localhost:8080/animals/5

# логи и остановка
docker compose logs animals-api catalog-api gateway
docker compose down
```

Результаты проверки (скриншоты и выводы `compose ps`, `curl`, `compose logs`, проверка сохранности данных) —
в [docs/kt4](docs/kt4).

Архитектура C4 и пояснения находятся в [docs/kt5](docs/kt5), [PNG схем](docs/kt5/architecture.png); итоговый проект и ответы на вопросы защиты — в [docs/final-project](docs/final-project/README.md). Копии схем по требованиям финального задания: [docs/architecture.drawio](docs/architecture.drawio), [docs/architecture.png](docs/architecture.png).

## Работа с Git (КТ 1)
- ветки: `main`, `feature/crud-api`, `feature/filters`, `docs/readme-status`;
- слияния `feature/crud-api` и `feature/filters` в `main` без конфликтов;
- слияние `docs/readme-status` вызвало конфликт — описание в [git-conflict.md](git-conflict.md);
- граф веток в GitHub Network — [git-network.png](git-network.png)
  (онлайн: https://github.com/ro22-it/pet-ads-service/network),
  он же в терминале — [git-log-graph.png](git-log-graph.png).

## Структура репозитория
| Путь | Контрольная точка |
|------|-------------------|
| `README.md`, `project-notes.md`, `api-plan.md`, `git-conflict.md`, `git-network.png` | КТ 1 — Git |
| `linux/` | КТ 2 — Linux (отчёт и команды) |
| `api/` | КТ 3 — API в Docker-контейнере |
| `docker-compose.yml`, `docs/kt4/` | КТ 4 — Compose: CRUD API + PostgreSQL |
| `docs/kt5/` | КТ 5 — архитектура C4 и подготовка к защите |
| `docs/final-project/` | Итоговый проект и описание системы |
