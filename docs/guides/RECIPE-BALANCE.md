# Баланс P2: изменения всех 51 рецепта до и после

> **Исторический отчёт P2.** Числа, уровни и режимы ниже относятся к прежнему этапу. Рабочий кандидат больше не требует исследований; текущий инженерный каталог и цены описаны в [руководстве](ENGINEERING.md). Старое сравнение рецептов сохранено без изменений.

Дополнение №41: карманный пульт (радио, уровень 2) стоит 1 приёмник, 1 схему, 2 железных самородка и 3 каменные кнопки, выдаёт один пульт. Все прежние 51 рецепт, цены и условия P2 неизменны; текущий каталог содержит 52 ID, 47 разных инженерных результатов. Таблицы ниже сохраняют историческое сравнение P2.

Если вы начинаете мир с нуля, откройте [три стартовых схемы](ENGINEERING.md). Если у вас уже есть техника, ничего пересобирать или возвращать не нужно: изменились следующие крафты, а не готовые вещи, записи и настройки. Предметы и рецепты сохранили свои ID; дата-паки могут переопределять те же рецепты. В меню инженерного стола всегда смотрите состав, действующий именно на вашем сервере.

## Что это меняет для игрока

- **Начало.** Инженерный стол, справочник, проигрыватель, студия записи и пустая пластинка вместе требуют ноль алмазов вместо четырёх. Проигрыватель и студия используют нотные блоки вместо ванильных проигрывателей. Старый рисунок пустой пластинки совпадал с компасом; теперь пластинка — железо, красная пыль, железо вертикально.
- **Аналоговое радио.** Сделайте две катушки и две платы, затем по одному динамику, антенне, корпусу и приёмнику. Для деталей достаточно ресурсов Верхнего мира; полная корзина для первого прибора приведена в [руководстве по столу](ENGINEERING.md). С Create дополнительно доступны оптовые партии катушек и динамиков, но ни станки Create, ни сам мод для обычного маршрута не нужны.
- **Цифровая техника.** Графическому процессору нужен один алмаз. Стена 3×3 с отдельной клавиатурой требует 10 алмазов вместо 148, без звёзд Незера (раньше девять). Это сравнение обычных рецептов из пустого запаса, с изготовлением целых партий общих деталей; это не полная стоимость стены и не замер игрового времени.
- **Пять уровней, те же сохранения.** Стол охватывает 46 разных инженерных результатов через 48 рецептов с Create или 46 без него. Ещё три обычных крафта не проходят через инженерный стол. В GATED важны личные исследования; LEGACY по умолчанию снимает эти ограничения, но не возвращает старые цены. Предметы в инвентаре, установленные устройства, их права доступа и изученные темы не нужно переносить. См. [как устроены 30 исследований](PROGRESSION.md).

## Как читать таблицы

Каждая строка — один рецепт и **одна партия**. Справа от стрелки — сколько предметов выдаётся, не цена за одну штуку. Перед ингредиентами модификации стоит `@` (`custommusic:`), без него — `minecraft:`; `#` обозначает тег, а скобки с `/` — выбор одного варианта. Например, `#planks` означает подходящие доски, а `(string / dried_kelp)` — **одна** нить или **одна** сушёная ламинария. Название предмета ведёт к его действующему JSON. Рецепт и результат совпадают по ID, кроме `create_coil` → `custommusic:coil` и `create_membrane` → `custommusic:membrane`. Эти два варианта появляются только при установленном Create и тоже выполняются на инженерном столе.

Уровни ниже соответствуют группам в дереве в игре (1–5), а не единому числовому замку. Внутри группы смотрите конкретные предпосылки в меню «Исследования». Стартовые рецепты не требуют знаний.

### Старт: обычный верстак

| Предмет и ID рецепта | Было (до P2) | Стало (P2) |
|---|---|---|
| [Записываемая пластинка](../../src/main/resources/data/custommusic/recipe/disc.json) (`disc`) | iron_ingot ×4, redstone → 1 | iron_ingot ×2, redstone → 1 |
| [Инженерный стол](../../src/main/resources/data/custommusic/recipe/engineering_table.json) (`engineering_table`) | iron_ingot ×3, #planks ×4, crafting_table → 1 | iron_ingot ×2, #planks ×4, crafting_table → 1 |
| [Справочник мультимедиа](../../src/main/resources/data/custommusic/recipe/guide_book.json) (`guide_book`) | book, redstone → 1 | book, (red_dye / redstone) → 1 |

**Форма тоже важна.** Сверху вниз, точка — пустая ячейка. Стол: `ЖЖЖ / ДВД / Д.Д` → `Ж.Ж / ДВД / Д.Д`. Пластинка: `.Ж. / ЖПЖ / .Ж.` → `Ж / П / Ж` одной колонкой. Ж — железный слиток, Д — доска, В — верстак, П — красная пыль. Книга как была, так и остаётся бесформенной.

### Уровень 1. Мастерская

| Предмет и ID рецепта | Было (до P2) | Стало (P2) |
|---|---|---|
| [Аудиокабель](../../src/main/resources/data/custommusic/recipe/audio_cable.json) (`audio_cable`) | copper_ingot ×2, dried_kelp ×2, redstone → 8 | copper_ingot ×2, (string / dried_kelp), redstone → 8 |
| [Усилительная плата](../../src/main/resources/data/custommusic/recipe/circuit.json) (`circuit`) | gold_ingot ×4, redstone ×2, quartz ×2, amethyst_shard → 1 | copper_ingot ×2, redstone ×2, paper → 2 |
| [Медная катушка](../../src/main/resources/data/custommusic/recipe/coil.json) (`coil`) | copper_ingot ×8, string → 1 | copper_ingot ×3, string → 2 |
| [Медная катушка](../../src/main/resources/data/custommusic/recipe/create_coil.json) (`create_coil`) · только с Create | copper_block → 1 | copper_block → 6 |
| [Проигрыватель на 20 пластинок](../../src/main/resources/data/custommusic/recipe/player.json) (`player`) | iron_ingot ×5, note_block ×2, jukebox, redstone → 1 | note_block, iron_ingot ×2, copper_ingot ×2 → 1 |
| [Панель киноэкрана](../../src/main/resources/data/custommusic/recipe/projection_screen.json) (`projection_screen`) | white_wool ×4, iron_nugget ×8, string ×4 → 8 | white_wool ×2, iron_nugget ×4, string ×2 → 8 |
| [Студия записи](../../src/main/resources/data/custommusic/recipe/writer.json) (`writer`) | iron_ingot ×5, redstone, diamond ×2, jukebox → 1 | note_block, iron_ingot ×3, copper_ingot ×2, redstone ×2, lever → 1 |

### Уровень 2. Компоненты

| Предмет и ID рецепта | Было (до P2) | Стало (P2) |
|---|---|---|
| [Усиленный блок питания](../../src/main/resources/data/custommusic/recipe/advanced_power_supply.json) (`advanced_power_supply`) | @circuit ×4, copper_block ×4, redstone_block ×4, blaze_rod ×4, amethyst_shard ×4 → 1 | @circuit ×2, @coil ×2, copper_ingot ×3, redstone ×4 → 1 |
| [Резонансная антенна](../../src/main/resources/data/custommusic/recipe/antenna.json) (`antenna`) | echo_shard, lightning_rod, blaze_rod → 1 | copper_ingot ×3, iron_nugget ×2 → 1 |
| [Латунный корпус](../../src/main/resources/data/custommusic/recipe/chassis.json) (`chassis`) | iron_block ×5, netherite_ingot, copper_block ×3 → 1 | iron_ingot ×4, copper_ingot ×2, #planks ×2 → 1 |
| [Кинотеатральный светильник](../../src/main/resources/data/custommusic/recipe/cinema_light.json) (`cinema_light`) | iron_ingot ×2, glass ×4, redstone, glowstone_dust ×2 → 1 | iron_ingot, glass ×2, torch, redstone → 1 |
| [Динамик](../../src/main/resources/data/custommusic/recipe/create_membrane.json) (`create_membrane`) · только с Create | phantom_membrane → 1 | phantom_membrane → 4 |
| [Мультимедийный кабель](../../src/main/resources/data/custommusic/recipe/media_cable.json) (`media_cable`) | copper_ingot ×2, lapis_lazuli, dried_kelp ×2 → 8 | @audio_cable ×4, lapis_lazuli, copper_ingot → 8 |
| [Динамик](../../src/main/resources/data/custommusic/recipe/membrane.json) (`membrane`) | iron_nugget ×4, leather ×4, phantom_membrane → 1 | paper ×2, leather, string → 2 |
| [Модуль памяти](../../src/main/resources/data/custommusic/recipe/memory_module.json) (`memory_module`) | @circuit ×2, redstone ×8, quartz ×4, iron_ingot ×2 → 1 | @circuit ×2, redstone ×3, lapis_lazuli, iron_nugget ×2 → 1 |
| [Оптоволокно](../../src/main/resources/data/custommusic/recipe/optical_fiber.json) (`optical_fiber`) | glass ×8, quartz ×4, copper_ingot ×4 → 4 | glass ×3, lapis_lazuli, copper_ingot → 4 |
| [Кварцевый приёмник](../../src/main/resources/data/custommusic/recipe/receiver.json) (`receiver`) | quartz, amethyst_shard ×2, diamond, echo_shard → 1 | @circuit, @coil, lapis_lazuli → 1 |
| [Усиленная рама](../../src/main/resources/data/custommusic/recipe/reinforced_frame.json) (`reinforced_frame`) | netherite_ingot, iron_block ×4, copper_block ×4 → 1 | iron_ingot ×6, copper_ingot ×2, iron_nugget ×4 → 1 |

### Уровень 3. Первые устройства

| Предмет и ID рецепта | Было (до P2) | Стало (P2) |
|---|---|---|
| [Контроллер кинотеатра](../../src/main/resources/data/custommusic/recipe/cinema_controller.json) (`cinema_controller`) | iron_ingot ×4, @circuit ×2, redstone ×4, @receiver → 1 | @receiver, @circuit ×2, lever ×2, iron_ingot ×2 → 1 |
| [Кинопроектор](../../src/main/resources/data/custommusic/recipe/cinema_projector.json) (`cinema_projector`) | @chassis ×2, @circuit ×6, amethyst_shard ×4, glass ×4, redstone ×8, quartz ×8 → 1 | @chassis, @circuit ×3, amethyst_shard ×2, glass ×3, torch ×2 → 1 |
| [Матрица дисплея](../../src/main/resources/data/custommusic/recipe/display_matrix.json) (`display_matrix`) | glass ×16, amethyst_shard ×4, glowstone ×4, @optical_fiber ×4, @circuit ×2 → 1 | glass ×6, amethyst_shard ×2, @optical_fiber ×2, @circuit ×2 → 1 |
| [Графический процессор](../../src/main/resources/data/custommusic/recipe/graphics_processor.json) (`graphics_processor`) | @memory_module ×2, @circuit ×4, diamond ×4, netherite_scrap ×2, gold_ingot ×8 → 1 | @memory_module, @circuit ×2, diamond, gold_ingot ×2 → 1 |
| [Наушники](../../src/main/resources/data/custommusic/recipe/headphones.json) (`headphones`) | @membrane ×2, @coil ×2, @circuit, iron_ingot ×3 → 1 | @membrane ×2, @coil ×2, @circuit, string ×2, iron_nugget ×4 → 1 |
| [Мультимедийный компьютер](../../src/main/resources/data/custommusic/recipe/multimedia_computer.json) (`multimedia_computer`) | @circuit ×6, @chassis ×2, glass ×4, quartz ×8, redstone ×8, @coil ×2 → 1 | @chassis, @memory_module ×2, @circuit ×2, @coil, glass ×2 → 1 |
| [Старый телевизор](../../src/main/resources/data/custommusic/recipe/old_tv.json) (`old_tv`) | @chassis, @circuit ×3, glass_pane ×4, redstone ×4, quartz ×4 → 1 | @chassis, @circuit, glass_pane ×3, @coil, redstone → 1 |
| [Старый телевизор: каналы](../../src/main/resources/data/custommusic/recipe/old_tv_channels.json) (`old_tv_channels`) | @chassis, @circuit ×3, glass_pane ×4, redstone ×4, quartz ×4 → 1 | @chassis, @circuit, glass_pane ×3, @coil, @receiver → 1 |
| [Радиоприёмник](../../src/main/resources/data/custommusic/recipe/radio.json) (`radio`) | @coil ×4, @circuit ×2, @membrane ×2, @antenna, @chassis, @receiver ×2 → 1 | @coil ×2, @circuit ×2, @membrane, @antenna, @chassis, @receiver → 1 |
| [Серверное хранилище](../../src/main/resources/data/custommusic/recipe/server_storage.json) (`server_storage`) | @chassis ×2, @circuit ×4, iron_ingot ×8, quartz ×4 → 1 | @chassis, @memory_module ×3, @circuit, iron_ingot ×2 → 1 |
| [Малая колонка](../../src/main/resources/data/custommusic/recipe/small_speaker.json) (`small_speaker`) | @coil, @membrane, @circuit, #planks ×4, copper_ingot ×2 → 1 | @coil, @membrane, @circuit, #planks ×2 → 1 |
| [Маленький телевизор](../../src/main/resources/data/custommusic/recipe/small_tv.json) (`small_tv`) | @chassis, @circuit ×3, glass_pane ×4, redstone ×4, quartz ×4 → 1 | @chassis, @circuit ×2, glass_pane ×4, lapis_lazuli ×2 → 1 |
| [Беспроводной приёмник](../../src/main/resources/data/custommusic/recipe/wireless_receiver.json) (`wireless_receiver`) | @antenna, @circuit ×2, @receiver, copper_ingot ×4 → 1 | @antenna, @receiver, @circuit, copper_ingot ×2 → 1 |
| [Беспроводной передатчик](../../src/main/resources/data/custommusic/recipe/wireless_transmitter.json) (`wireless_transmitter`) | @antenna, @circuit ×2, @receiver, copper_ingot ×4 → 1 | @antenna, @receiver, @circuit, @coil ×2, redstone ×2 → 1 |

### Уровень 4. Системы

| Предмет и ID рецепта | Было (до P2) | Стало (P2) |
|---|---|---|
| [Аудиоусилитель](../../src/main/resources/data/custommusic/recipe/audio_amplifier.json) (`audio_amplifier`) | @coil ×5, @membrane ×4, @circuit ×4, @chassis, copper_ingot ×8 → 1 | @chassis, @coil ×3, @circuit ×2, @advanced_power_supply → 1 |
| [Аудиоконтроллер](../../src/main/resources/data/custommusic/recipe/audio_controller.json) (`audio_controller`) | @coil ×5, @membrane ×4, @circuit ×4, @chassis, copper_ingot ×8 → 1 | @chassis, @circuit ×3, @receiver, lever ×2 → 1 |
| [Концертная колонка](../../src/main/resources/data/custommusic/recipe/concert_speaker.json) (`concert_speaker`) | @coil ×3, @membrane ×2, @circuit ×2, @chassis, copper_ingot ×4 → 1 | @chassis, @coil ×4, @membrane ×3, @circuit ×2, @advanced_power_supply → 1 |
| [Контроллер ввода](../../src/main/resources/data/custommusic/recipe/control_chipset.json) (`control_chipset`) | @graphics_processor, @memory_module ×4, netherite_scrap ×2, ender_pearl ×4 → 1 | @graphics_processor, @memory_module, @circuit ×2, quartz ×2 → 1 |
| [DJ-контроллер](../../src/main/resources/data/custommusic/recipe/dj_controller.json) (`dj_controller`) | @chassis, @circuit ×4, @coil ×2, comparator ×2, quartz ×4 → 1 | @chassis, @circuit ×3, @receiver, comparator ×2, @audio_cable ×2 → 1 |
| [Домашняя колонка](../../src/main/resources/data/custommusic/recipe/home_speaker.json) (`home_speaker`) | @coil ×2, @membrane, @circuit, @chassis, copper_ingot ×2 → 1 | @chassis, @coil ×2, @membrane, @circuit, #planks ×2 → 1 |
| [Большой монитор](../../src/main/resources/data/custommusic/recipe/large_monitor.json) (`large_monitor`) | @chassis, @circuit ×7, glass_pane ×9, redstone ×4, quartz ×4 → 1 | @chassis, @display_matrix ×2, @circuit, glass_pane ×4, @media_cable ×2 → 1 |
| [Большой телевизор](../../src/main/resources/data/custommusic/recipe/large_tv.json) (`large_tv`) | @chassis, @circuit ×9, glass_pane ×11, redstone ×4, quartz ×4 → 1 | @chassis, @display_matrix ×2, @receiver, @circuit ×2, glass_pane ×6 → 1 |
| [Линейный массив](../../src/main/resources/data/custommusic/recipe/line_array_speaker.json) (`line_array_speaker`) | @coil ×4, @membrane ×3, @circuit ×3, @chassis, copper_ingot ×6 → 1 | @chassis, @coil ×6, @membrane ×4, @circuit ×3, @advanced_power_supply, @reinforced_frame → 1 |
| [Средний телевизор](../../src/main/resources/data/custommusic/recipe/medium_tv.json) (`medium_tv`) | @chassis, @circuit ×6, glass_pane ×7, redstone ×4, quartz ×4 → 1 | @chassis, @display_matrix, @receiver, @circuit, glass_pane ×4 → 1 |
| [Уличная колонка](../../src/main/resources/data/custommusic/recipe/outdoor_speaker.json) (`outdoor_speaker`) | @coil ×3, @membrane ×2, @circuit ×2, @chassis, copper_ingot ×4 → 1 | @chassis, @coil ×3, @membrane ×2, @circuit, copper_ingot ×4 → 1 |
| [Сабвуфер](../../src/main/resources/data/custommusic/recipe/subwoofer.json) (`subwoofer`) | @coil ×4, @membrane ×3, @circuit ×3, @chassis, copper_ingot ×6 → 1 | @chassis, @coil ×3, @membrane ×3, @circuit, #planks ×4 → 1 |
| [Сенсорный слой](../../src/main/resources/data/custommusic/recipe/touch_sensor.json) (`touch_sensor`) | @display_matrix, @circuit ×4, quartz ×8, redstone ×8 → 1 | @display_matrix, @circuit, quartz ×2, redstone ×2 → 1 |
| [Настенная колонка](../../src/main/resources/data/custommusic/recipe/wall_speaker.json) (`wall_speaker`) | @coil ×2, @membrane, @circuit, @chassis, copper_ingot ×2 → 1 | @chassis, @coil ×2, @membrane, @circuit, iron_ingot ×2 → 1 |

### Уровень 5. Веб-комплекс

| Предмет и ID рецепта | Было (до P2) | Стало (P2) |
|---|---|---|
| [Составной веб-дисплей](../../src/main/resources/data/custommusic/recipe/web_display_panel.json) (`web_display_panel`) | @display_matrix ×8, @touch_sensor ×4, @control_chipset ×4, @advanced_power_supply ×2, @reinforced_frame ×4, nether_star → 1 | @display_matrix, @touch_sensor, @control_chipset, @advanced_power_supply, @reinforced_frame, glass ×2 → 1 |
| [Веб-клавиатура](../../src/main/resources/data/custommusic/recipe/web_keyboard.json) (`web_keyboard`) | @control_chipset, @reinforced_frame, @optical_fiber ×8, @circuit ×4, gold_ingot ×4 → 1 | @control_chipset, @reinforced_frame, @optical_fiber ×2, @circuit ×2, stone_button ×4 → 1 |

## Что подтверждает сравнение

Таблицы сверены с файлами рецептов на базе P1 `68077b60` и в рабочей версии P2. Сопоставлены все 51 файла, станции, выходные ID, условия Create и прямые расходы. По расчёту графа без Create доступны 46 инженерных рецептов, с ним — 48, в обоих случаях достижимы 30 исследований. Для трёх стартовых схем статически проверены 887 обычных shaped/shapeless рецептов ванильной Java 1.21.1: новая пластинка больше не совпадает с компасом. Специальные рецепты и сторонние дата-паки в это сравнение не входят.

Статический расчёт не заменяет запуск NeoForge, проверку сервера с Create, прохождение в survival или замер времени добычи. Результаты P1 и более старых релизов не являются результатами испытаний P2.
