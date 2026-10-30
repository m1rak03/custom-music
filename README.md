# CustomMusic Multimedia 1.9.0 · Своя музыка

Minecraft **1.21.1** · NeoForge **21.1.262** · Java **21**

[Русский](#русский) · [English](#english)

![Компьютер / Computer](docs/images/computer-ru.png)

## Русский

Мультимедийный мод: записываемые MP3-пластинки, проигрыватель на 20 дисков, интернет-радио, встроенный Chromium, колонки с настоящим EQ/сабвуфером, кабельные и защищённые беспроводные сети, инженерный стол и мультимедийный компьютер.

**1.9.0:** компьютер с оконным рабочим столом, браузером, музыкальным приложением, устройствами и настройками; отдельная верхняя вкладка творческого инвентаря; полная русская и английская локализация игровых интерфейсов и сообщений.

### Установка

1. Установите Minecraft 1.21.1, NeoForge 21.1.262 либо совместимую новую версию ветки 21.1 и Java 21.
2. [Скачайте JAR](dist/custommusic-1.21.1-1.9.0.jar), поместите в `mods` на сервере и клиентах. Старый JAR замените новым.
3. JLayer и MCEF уже внутри мода. Нативные библиотеки Chromium могут скачиваться при первом запуске.

[Компьютер](COMPUTER.md) · [Аудиооборудование](EQUIPMENT.md) · [Кабели](CABLES.md) · [Беспроводная связь](WIRELESS.md) · [Интернет-музыка](INTERNET.md) · [Радио](RADIO.md) · [Браузер](BROWSER.md) · [Инженерный стол и дата-паки](ENGINEERING.md)

Видеораздел компьютера подготовлен для будущего плеера; телевизоры, проекторы и воспроизведение видео этой версией не добавлены. Браузер работает внутри игры и не заменяет системный. Названия пользовательских записей и содержимое сайтов не переводятся автоматически.

### Сборка

Windows: `gradlew.bat build`. Linux/macOS: `./gradlew build`. Нужна Java 21. Результат — `build/libs`. Игровые тесты: `gradlew.bat runGameTestServer`. Не запускайте автоматические клиентские сценарии в своём игровом мире: используйте отдельную копию `UiTest`.

## English

A multimedia mod with recordable MP3 discs, a 20-disc player, internet radio, embedded Chromium, speakers with actual EQ/subwoofer filtering, cable networks, ownership-checked wireless links, an Engineering Table and a Multimedia Computer.

**1.9.0:** a windowed desktop reusing the existing browser/music systems, connected-device listing, settings, a dedicated top-row creative tab and complete Russian/English localization of game interfaces and messages.

[Download JAR](dist/custommusic-1.21.1-1.9.0.jar) · [Complete English guide](GUIDE.en.md)

Install the JAR in `mods` on the server and every client, replacing older versions. JLayer and MCEF are bundled; Chromium native libraries may download on first launch. Build with `gradlew.bat build` or `./gradlew build`, using Java 21. Output: `build/libs`.

The computer's video workspace is reserved for a future player; this release does not add TVs/projectors/video playback. The in-game browser does not replace OS browser defaults. Website content and user-created track/network names are not automatically translated.

![Встроенный браузер / Embedded browser](docs/images/browser-en.png)

## Development

- Shared source decoding and bounded PCM fan-out: `client/SharedAudioStreams`.
- Real per-output DSP: `client/OutputEqualizer`, `client/EqualizedStream`.
- Event-driven loaded-device graph: `network/AudioNetworks`, `network/CableGraph`.
- Computer state/control contract: `ComputerEntity`, `ComputerMenu`, `MultimediaEndpoint`.
- Desktop composition: `client/ComputerScreen`; existing `client/BrowserScreen` provides Chromium.
- All equipment recipes use `custommusic:engineering` and support datapacks.
- Translations: `assets/custommusic/lang/ru_ru.json` and `en_us.json`; see [localization notes](LOCALIZATION.md).
- Runtime caches, worlds, credentials and test output directories are not source artifacts.

MIT project license; bundled third-party notices and sources are in `third-party/`. Texture-generation prompts and original atlases are in `art/`.
