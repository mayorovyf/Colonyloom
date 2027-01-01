# Проверка Colonyloom 0.6.0 Alpha 6

Minecraft 1.21.1 · NeoForge 21.1.259 · Java 21 · выделенный сервер на этом компьютере · сид 1

## Нагрузка на 1 200 жителей

В каждом прогоне сервер создал новый мир, нашёл деревню в лесу и добавил жителей обычным серверным способом по 10 за тик. В поселении размещены плавильня, мастерская плотника, кузница, пост охраны и курьер. Для испытания 64 чанка вокруг центра оставались загруженными. Начальные позиции населения распределены по квадрату 64 × 64 блока. Серверу выделено 4 ГиБ кучи. JVM видела 5 процессоров. Дистанции обзора и симуляции равны четырём чанкам. Клиентов и прочих модов сборки игрока не было. Целевая частота равна 20 TPS. Генерация, появление населения и прогрев не входят в замер.

| Этап | Тиков | Время, с | TPS | Среднее, мс | Медиана, мс | P95, мс | P99, мс | Пик, мс | Дольше 50 мс |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| После увеличения лимитов | 500 | 24,993 | 20,00 | 27,508 | 24,739 | 37,825 | 45,115 | 78,623 | 3 |
| После исправления переходов | 2000 | 101,200 | 19,76 | 33,248 | 32,411 | 46,481 | 52,583 | 87,017 | 35 |
| После изменения выдачи инструментов | 500 | 24,991 | 20,00 | 30,972 | 30,112 | 41,094 | 55,214 | 66,605 | 6 |

TPS вычислены по времени между началом и концом замера. В таблице округление до сотых и ограничение целевыми 20 TPS. Небольшие превышения 20 в сырых данных возможны при компенсации отставания. Длительности серверных тиков считывались из буфера Minecraft каждые 100 тиков. P95 означает время, в которое уложились 95% тиков.

На каждом контрольном срезе раз в 20 тиков все 1 200 жителей были живы и допущены к симуляции. У всех выросли счётчики времени Minecraft и личных часов ИИ. Эти проверки подтверждают участие жителей в симуляции. Планирование распределено во времени. Короткий контрольный прогон после изменения выдачи инструментов использует код итогового JAR. Длинный прогон сделан после исправления маршрутов, до последнего изменения выдачи инструментов. В длинном прогоне рабочие действия выполняли шесть жителей. Остальные спали, общались, шли по делам или занимались другими личными делами. Сервер с 1 200 занятыми рабочими местами, графический клиент, сетевую задержку и длительную игру с крупным модпаком эти замеры не охватывают.

## Перемещения

Точки записывались раз в секунду игрового времени. Числа показывают максимальное смещение от первой позиции на плоскости XZ. Столбцы вложены друг в друга. Остановка у рабочего места или сон тоже возможны.

| Сценарий | Жителей | От 4 блоков | От 12 блоков | От 24 блоков | Максимум, блоков | Чанков посещено |
|---|---:|---:|---:|---:|---:|---:|
| Патруль и прогулки | 6 | 6 | 6 | 6 | 61,7 | 23 |
| После увеличения лимитов | 1200 | 719 | 180 | 12 | 31,8 | 32 |
| После исправления переходов | 1200 | 1134 | 731 | 190 | 52,7 | 33 |
| После изменения выдачи инструментов | 1200 | 797 | 201 | 17 | 32,4 | 34 |

В отдельном сценарии на 4 000 игровых тиков назначили одного вооружённого стражника. При очередной проверке до края территории оставалось 0 блоков. Патруль проверяли на версии с исправленными переходами до последней доработки снабжения. Ранее при временной приостановке движения на стыке чанков задание оставалось у жителя, но продолжения пути не происходило. Добавлена очередь восстановления маршрутов. В одном из прогонов до увеличения очереди заявок из 1 200 тел одновременно допускалось к симуляции от 1 102 до 1 152. После исправления повторили измерение с полной группой.

## Проверки снабжения

В отдельных копиях тестового мира блоки готовых домов заменялись блоками рабочих зданий с закреплёнными взрослыми сотрудниками. Рабочие места и исходное сырьё заданы сценарием. Все последующие действия выполняли жители. Для проверки логики сервер ускоряли до 110 тиков в секунду. Эти прогоны не используются для оценки TPS.

**Меч и броня.** Плавильня получила 16 единиц необработанного железа и два угля, плотник — восемь дубовых брёвен. Проверены успешные операции плавильщика, плотника и кузнеца, наличие меча в инвентаре и железного нагрудника в слоте стражника. Курьер доставил слитки и меч. Стражник забрал нагрудник и шлем. В одном из первых прогонов курьер надевал чужую броню. Перевозимое снаряжение теперь исключено из его автоматической экипировки.

**Лесоруб.** Работа начинается без готового топора. Плотнику выдали восемь дубовых брёвен. Кузнец сделал из досок палки и деревянный топор, а курьер доставил топор лесорубу. На отметке 3 360 обнаружены первая единица износа топора и добытое дубовое бревно в корзине лесоруба.

**Автоматические тесты.** Прошли все 537 проверок Gradle, ошибок и пропусков нет. Проверено распределение обработчиков для 45 профессий, состав 272 рецептов и путей получения материалов, отключённые рецепты, циклы, экипировка, границы территории и восстановление движения. Это не отдельные игровые испытания каждой профессии.

## Выдержки из журналов сервера

Команды воспроизведения приведены в docs/ru/verification.md архива исходников.

### После увеличения лимитов

```text
BENCH_START tick=480 loaded=1200 present=1200 rate=20.0
BENCH_RESULT ticks=500 sec=24.993 tps=20.006 avg_ms=27.508 p50_ms=24.739 p95_ms=37.825 p99_ms=45.115 max_ms=78.623 over50=3 live_min=1200 present_min=1200 ticking=1200 minds=1200 activity=1200 avg_activity=1094.0 jobs=6 heap=2640
BENCH_ADMISSION peak=1200 mean=1200.0 paused_samples={}
WALK_RESULT total=1200 moved4=719 moved12=180 moved24=12 max=31.8 chunks=32 guard_edge=42 activities=[colonyloom:bed_rest, colonyloom:botany, colonyloom:collect_drops, colonyloom:conversation, colonyloom:draw_plans, colonyloom:exercise, colonyloom:explore, colonyloom:handicraft, colonyloom:keep_diary, colonyloom:meditate, colonyloom:people_watch, colonyloom:see_doctor, colonyloom:sing, colonyloom:sketch, colonyloom:sleep, colonyloom:tend_patient, colonyloom:work_craft, colonyloom:work_post]
VILLAGE_RESULT seed=1 PASS tps
```

### После исправления переходов

```text
BENCH_START tick=480 loaded=1200 present=1200 rate=20.0
BENCH_RESULT ticks=2000 sec=101.200 tps=19.763 avg_ms=33.248 p50_ms=32.411 p95_ms=46.481 p99_ms=52.583 max_ms=87.017 over50=35 live_min=1200 present_min=1200 ticking=1200 minds=1200 activity=1200 avg_activity=1035.6 jobs=6 heap=1370
BENCH_ADMISSION peak=1200 mean=1200.0 paused_samples={}
WALK_RESULT total=1200 moved4=1134 moved12=731 moved24=190 max=52.7 chunks=33 guard_edge=24 activities=[colonyloom:bed_rest, colonyloom:botany, colonyloom:carve, colonyloom:chat_with_friend, colonyloom:conversation, colonyloom:cry, colonyloom:draw_plans, colonyloom:exercise, colonyloom:explore, colonyloom:handicraft, colonyloom:keep_diary, colonyloom:meditate, colonyloom:observe_building, colonyloom:people_watch, colonyloom:read, colonyloom:see_doctor, colonyloom:seek_shelter, colonyloom:sing, colonyloom:sketch, colonyloom:sleep, colonyloom:swim, colonyloom:tend_patient, colonyloom:walk, colonyloom:watch_clouds, colonyloom:work_craft, colonyloom:work_post, colonyloom:work_site]
VILLAGE_RESULT seed=1 PASS tps
```

### После изменения выдачи инструментов

```text
BENCH_START tick=480 loaded=1200 present=1200 rate=20.0
BENCH_RESULT ticks=500 sec=24.991 tps=20.007 avg_ms=30.972 p50_ms=30.112 p95_ms=41.094 p99_ms=55.214 max_ms=66.605 over50=6 live_min=1200 present_min=1200 ticking=1200 minds=1200 activity=1200 avg_activity=1084.8 jobs=6 heap=429
BENCH_ADMISSION peak=1200 mean=1200.0 paused_samples={}
WALK_RESULT total=1200 moved4=797 moved12=201 moved24=17 max=32.4 chunks=34 guard_edge=27 activities=[colonyloom:bed_rest, colonyloom:botany, colonyloom:carve, colonyloom:conversation, colonyloom:draw_plans, colonyloom:exercise, colonyloom:explore, colonyloom:handicraft, colonyloom:keep_diary, colonyloom:people_watch, colonyloom:read, colonyloom:see_doctor, colonyloom:sing, colonyloom:sketch, colonyloom:sleep, colonyloom:tend_patient, colonyloom:work_craft, colonyloom:work_post]
VILLAGE_RESULT seed=1 PASS tps
```

### Патруль

```text
WALK_RESULT total=6 moved4=6 moved12=6 moved24=6 max=61.7 chunks=23 guard_edge=0 activities=[colonyloom:botany, colonyloom:conversation, colonyloom:exercise, colonyloom:explore, colonyloom:keep_diary, colonyloom:observe_building, colonyloom:people_watch, colonyloom:read, colonyloom:see_doctor, colonyloom:sing, colonyloom:sleep, colonyloom:tend_patient, colonyloom:walk, colonyloom:work_post, colonyloom:work_site]
VILLAGE_RESULT seed=1 PASS routes
```

### Заказ охраны

```text
INDUSTRY_START [GUARD_TOWER, BLACKSMITH, SMELTERY, CARPENTER_HUT, COURIER_HUT]
SUPPLY_DONE COURIER_HUT item=minecraft:iron_ingot count=16 for=BLACKSMITH
SUPPLY_DONE COURIER_HUT item=#minecraft:planks count=1 for=SMELTERY
SUPPLY_DONE BLACKSMITH item=#minecraft:planks count=2 for=BLACKSMITH
SUPPLY_DONE GUARD_TOWER item=minecraft:iron_chestplate count=1 for=GUARD_TOWER
SUPPLY_DONE GUARD_TOWER item=minecraft:iron_helmet count=1 for=GUARD_TOWER
SUPPLY_DONE COURIER_HUT item=minecraft:iron_sword count=1 for=GUARD_TOWER
VILLAGE_RESULT seed=1 PASS industry guard=true sword=true made=true courier=3 elapsed=2280
```

### Лесоруб

```text
INDUSTRY_START [LUMBERJACK, BLACKSMITH, CARPENTER_HUT, COURIER_HUT]
SUPPLY_DONE COURIER_HUT item=#minecraft:planks count=2 for=BLACKSMITH
SUPPLY_DONE COURIER_HUT item=#minecraft:planks count=2 for=BLACKSMITH
SUPPLY_DONE COURIER_HUT item=#minecraft:planks count=1 for=BLACKSMITH
SUPPLY_DONE COURIER_HUT item=minecraft:wooden_axe count=1 for=LUMBERJACK
FOREST_STEP 3360 at=BlockPos{x=218, y=66, z=177} tool=1 minecraft:wooden_axe wear=1 cargo=[1 minecraft:oak_log] smith=2 saw=2
VILLAGE_RESULT seed=1 PASS forestry elapsed=3360 axe=1 minecraft:wooden_axe wear=1
```
