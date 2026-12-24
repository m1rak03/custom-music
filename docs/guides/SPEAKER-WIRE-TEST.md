# Проверка кабеля и медиаканала / Cable and media channel test

**Открой меню излучающей колонки → «Проверка кабеля».** Выбери грань по мировым осям: Y− вниз, Y+ вверх, Z− север, Z+ юг, X− запад, X+ восток. Панель показывает, есть ли у выбранной грани примыкающий аудио- или медиапровод и направлен ли его конец к колонке. Один кабель одного типа считается одной секцией; боковые ветви того же типа тоже входят в итог, кольца не считаются дважды.

Тест идёт по взаимно соединённым сторонам блоков проводов. Он не проходит сквозь устройства, не выбирает источник и не доказывает, что кабель доходит до конкретного приёмника. Максимум 32 секции, на удалении до 6 блоков по осям от колонки и в пределах обычной досягаемости меню (8 блоков от игрока). Недоступная или незагруженная область и предел обхода отмечаются как неполные данные, а не как доказанный обрыв. Результат обновляется примерно каждые 10 клиентских тиков, пока открыта панель.

Строка канала показывает **сохранённое назначение** медиавхода: левый, правый или моносмесь. Статус маршрута сообщает сама колонка; он не измеряет сигнал в выбранном ответвлении. Ничего не воспроизводится. Назад или Esc возвращает в обычное меню. Усилители и контроллеры без собственного звукового выхода не показывают эту проверку.

**Open an emitting speaker → Cable test.** Choose a face in world axes: Y− down, Y+ up, Z− north, Z+ south, X− west, X+ east. The panel distinguishes audio and media cable, shows whether its arm contacts that speaker face, and counts nearby connected cable blocks of the same family. Branches count; a loop counts each block once.

Only matching arms on neighbouring cable blocks are followed, never through another device. A trace is not a claim that a particular remote source is connected. The check is capped at 32 segments, a Manhattan radius of 6 from the speaker and ordinary 8-block interaction reach from the player; inaccessible areas and test limits are reported as partial rather than a confirmed break. The result refreshes approximately every 10 client ticks while the panel is open.

The channel is the assigned **media-input role** (left, right or mono mix). A speaker-reported route is not a measurement of signal on the selected branch. There is no audio playback, channel change or source switch. Back or Esc returns to the controls. Non-emitting amplifiers and controllers do not offer this test.
