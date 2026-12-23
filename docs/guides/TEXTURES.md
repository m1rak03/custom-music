# Текстуры версии 1.3.0

Исправлены ссылки моделей: вместо несуществующего `minecraft:block/cube_orientable`
используется настоящий шаблон `minecraft:block/orientable`. Проверены спрайты
всех шести граней в игровом клиенте. Пиксельные изображения ниже сохранены,
изменение исправляет их подключение.

Созданы встроенным **image_gen** по навыку **imagegen**. Исходник — один атлас
4×4 с шестнадцатью различимыми элементами. Грани и предметы технически вырезаны
из ячеек и приведены к 32×32 методом ближайшего соседа. Однотонный пурпурный фон
предметных ячеек превращён в прозрачность.

Блоки отличаются материалами: студия — медь и красный индикатор, проигрыватель —
тёмное дерево, радио — зелёная панель с кремовой шкалой, инженерный стол — железная
рама и деревянная поверхность с чертежом.

Активные грани в `src/main/resources/assets/custommusic/textures/block/`:

- `writer_front.png`, `player_front.png`, `radio_front.png`, `engineering_front.png`;
- `wood_side.png`, `copper_side.png`, `radio_side.png`, `engineering_top.png`.

Пластинка и детали в `src/main/resources/assets/custommusic/textures/item/`:

- `disc.png`, `coil.png`, `circuit.png`, `membrane.png`;
- `antenna.png`, `chassis.png`, `receiver.png`.

`gear.png` — дополнительный элемент набора, отдельного предмета-шестерни в версии
1.2.0 нет. Файлы подключены через JSON-модели. Предыдущий `hifi_atlas.png` новыми
моделями не используется.

## Итоговый промпт

```text
One square game texture atlas, EXACT 4 by 4 grid of 16 equal tiles, no gutters no text. Authentic Minecraft vanilla 16x16 pixel art per tile, very simple chunky pixels, limited earthy colors, flat orthographic textures, NO gradients, NO photorealism, NO perspective. All 16 tiles fill squares. Top row left to right: (1) spruce and red-copper disc recording machine front red record lamp (2) dark oak jukebox front with black speaker and yellow disc slot (3) moss-green vintage radio front with cream tuning dial and round black speaker (4) iron-and-spruce engineering workbench front with drawer. Second row: (5) plain spruce plank machine side (6) riveted copper machine side (7) green painted radio side (8) engineer workbench top with blue blueprint and tiny copper tools. Third row: (9) black music disc with red center on flat magenta background (10) copper wire coil on magenta background (11) green printed circuit board on magenta background (12) round black speaker membrane on magenta background. Fourth row: (13) copper antenna part on magenta background (14) brass radio chassis on magenta background (15) quartz crystal receiver on magenta background (16) small brass gear on magenta background. Item tiles use solid bright magenta background for chroma key. Block tiles opaque edge to edge. Crisp nearest-neighbor pixel grid. Strongly distinct objects compatible with Minecraft and Create aesthetics. NO rendered cubes, no labeling, no borders between tiles.
```
