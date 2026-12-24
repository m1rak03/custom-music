# CustomMusic Multimedia

**Последний релиз — [1.30.2](https://github.com/m1rak03/custom-music/releases/tag/v1.30.2).**

**В разработке: новая линейка 1.0.0.** Версии `1.0.0-alpha.N` предназначены для тестирования. Стабильная 1.0.0 ещё не опубликована. [Версионирование и порядок выпуска](docs/guides/RELEASE-PROCESS.md).

Minecraft **1.21.1** · NeoForge **21.1.262** · Java **21**

Мультимедийный мод: MP3-пластинки, интернет-радио, Chromium-браузер, колонки и сети аудио, инженерный стол, компьютер, общие веб-дисплеи и проектор. Интерфейс игры и руководство доступны на русском и английском.

[Документация](docs/README.md) · [Руководство на английском](docs/guides/GUIDE.en.md) · [Все версии](https://github.com/m1rak03/custom-music/releases)

## Установка

1. Установите Minecraft 1.21.1, NeoForge 21.1.262 и Java 21.
2. Скачайте [CustomMusic 1.30.2 JAR](https://github.com/m1rak03/custom-music/releases/download/v1.30.2/custommusic-1.21.1-1.30.2.jar) и поместите один и тот же файл в `mods` сервера и всех клиентов. Удалите старые версии мода.
3. При первом запуске Windows x64 Chromium извлекается из JAR автоматически. Дополнительные библиотеки скачивать не требуется.

Сборка: `gradlew.bat build` (Windows) или `./gradlew build -PpythonExe=python3` (Linux/macOS). Linux/macOS сервер может работать без браузера; встроенный Chromium включён только для Windows x64 клиентов.

## В работе: экономика P2

В этой ветке изменены состав или выход каждого из 51 встроенного рецепта. Для первой записи и радио не нужны алмазы; уже созданную технику пересобирать не требуется. [Рецепты до и после](docs/guides/RECIPE-BALANCE.md) · [Исследования и режимы мира](docs/guides/PROGRESSION.md). P2 — обозначение этапа разработки, а не номер опубликованного JAR.

## Обновление 1.30.2

Обновлены запуск трансляции при выходе через Esc, подключение зрителей к проектору и расчёт громкости колонок для каждого игрока. Добавлена защита каталога серверного хранилища. [Все изменения и результаты тестов](docs/history/UPDATE-1.30.2.md) · [SHA-256](https://github.com/m1rak03/custom-music/releases/download/v1.30.2/custommusic-1.21.1-1.30.2.jar.sha256).

## Обновление 1.30.1

Размер JAR уменьшен на 25,7 %. Обновлены захват мыши на дисплеях, выход по Esc, работа наушников и серверного хранилища. [Описание изменений и проверок](docs/history/UPDATE-1.30.1.md) · [SHA-256](https://github.com/m1rak03/custom-music/releases/download/v1.30.1/custommusic-1.21.1-1.30.1.jar.sha256).

## Обновление 1.30.0

- Общий браузерный дисплей теперь передаёт звук подключённым колонкам всем зрителям; локальный звук дисплея заглушён, аудио не дублируется по колонкам.
- Добавлены поток кадров до 1080p, несколько профилей FPS/качества, ограничение пропускной способности и приоритет аудио.
- Исправлены захват поверхности браузера и вывод видео на проектор.
- Медиа-сессии работают через игровое соединение; версии протоколов требуют обновить сервер и клиентов одновременно.

Подробности: [обновление 1.30](docs/history/UPDATE-1.30.md), [проверки](docs/reports/VERIFICATION-1.30.json), [английское руководство](docs/guides/GUIDE.en.md).

Некоторые сайты запрещают экспорт медиа или требуют DRM/кодек/авторизацию; ограничения источников не обходятся. Удалённое соединение Porthole и сторонние сайты остаются предметом ручной проверки.

## Сборка и разработка

Проект использует NeoForge ModDevGradle, Java 21 и Gradle Wrapper. Перед сборкой установите Git LFS и выполните `git lfs pull` для загрузки архива Chromium. Готовые JAR доступны в [GitHub Releases](https://github.com/m1rak03/custom-music/releases). Для сборки нужен Python 3 с модулем lzma. Зависимости XZ for Java, MCEF, JLayer и DNSJava включены в проект согласно их лицензиям; уведомления третьих сторон находятся в `src/main/resources/META-INF/licenses` и `third-party`.

Архив проверки версии 1.30.0 — [VERIFICATION-1.30.json](docs/reports/VERIFICATION-1.30.json). История изменений: [UPDATE-1.30.md](docs/history/UPDATE-1.30.md).

### Проверки перед сборкой

- Команда `gradlew.bat build` запускает тесты и собирает мод в `build/libs/`.
- Команда `python tools/check_translations.py` сверяет языковые файлы и форматы параметров.
- В [документации](docs/README.md) собраны руководства, сценарии ручных проверок и архив результатов.

## English

CustomMusic is a Minecraft multimedia mod with recordable MP3 discs, Internet radio, embedded Chromium, speakers and audio networks, an Engineering Table, a computer, shared web displays and a projector. Game UI and the guide are available in Russian and English.

Install the same [1.30.2 JAR](https://github.com/m1rak03/custom-music/releases/download/v1.30.2/custommusic-1.21.1-1.30.2.jar) on the Minecraft 1.21.1 / NeoForge 21.1.262 server and every client. Java 21 is required. Windows x64 Chromium natives extract from the JAR on first launch; no separate download is needed. Building requires Python 3 with lzma. Build with `gradlew.bat build` or `./gradlew build`.

Version 1.30.2 improves projector streaming, speaker volume for individual listeners and storage catalog recovery.

Version 1.30.1 reduces the JAR size by 25.7% and improves mouse capture, Esc handling, headphones, server storage and proxy support.

Version 1.30.0 routes shared browser audio to connected speakers, improves browser/display streaming quality and fixes projector output. Update the server and all clients together because media protocol versions changed. DRM and source restrictions are not bypassed. Remote Porthole connectivity and third-party websites still require manual testing.

See [English guide](docs/guides/GUIDE.en.md), [version notes](docs/history/UPDATE-1.30.md), and [verification report](docs/reports/VERIFICATION-1.30.json).
