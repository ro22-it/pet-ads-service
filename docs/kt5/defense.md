# Защита архитектуры Pet Ads Service

Pet Ads Service — сервис объявлений о животных: владелец размещает объявление, а будущий хозяин ищет питомца, фильтрует каталог и может сохранить объявление в избранное.

На C4 Context показаны роли пользователей и система целиком. На Container видны клиент, Nginx API Gateway, три Java API, PostgreSQL и Redis. На Component показаны реальные внутренние части Animals API: `App`, `Json`, `Animal`, `AnimalRepository` и таблица PostgreSQL.

Animals API выполняет CRUD объявлений. Catalog API читает и фильтрует каталог, используя Redis-кэш. Favorites API добавляет, показывает и удаляет избранные объявления пользователя. Gateway направляет `/catalog` в Catalog API, `/favorites` в Favorites API, остальные пути — в Animals API. Все три API сохраняют/читают данные в PostgreSQL; каталог дополнительно использует Redis.

PostgreSQL хранит объявления и избранное между перезапусками благодаря тому `db_data`. Redis выбран для ускорения повторных чтений каталога; кэш живёт 60 секунд. Gateway даёт клиенту одну входную точку и маршрутизирует HTTP-запросы.

## Демонстрация

```bash
bash scripts/run-macos.sh
docker compose ps
curl http://localhost:8080/health
curl http://localhost:8080/animals
curl http://localhost:8080/catalog
curl -X POST http://localhost:8080/favorites -H 'Content-Type: application/json' -d '{"userId":1,"animalId":1}'
curl 'http://localhost:8080/favorites?userId=1'
docker compose logs animals-api catalog-api favorites-api gateway
```

Сборка трёх Java-образов и запуск Compose проверены в Colima. Все шесть сервисов отображались в `docker compose ps`, PostgreSQL и Redis были `healthy`. `/health`, `/animals`, фильтр `/catalog?type=cat`, добавление и чтение `/favorites` вернули ожидаемые ответы. После перезапуска PostgreSQL объявления и избранное сохранились. Текстовый вывод сохранён в `docs/final-project/verification.md`.
