# CustomMusic Multimedia 1.30.0

Minecraft **1.21.1** · NeoForge **21.1.262** · Java **21**

Мультимедийный мод: MP3-пластинки, интернет-радио, Chromium-браузер, колонки и сети аудио, инженерный стол, компьютер, общие веб-дисплеи и проектор. Интерфейс игры и руководство доступны на русском и английском.

## Установка

1. Установите Minecraft 1.21.1, NeoForge 21.1.262 и Java 21.
2. Скачайте [CustomMusic 1.30.0 JAR](dist/custommusic-1.21.1-1.30.0.jar) и поместите один и тот же файл в `mods` сервера и всех клиентов. Удалите старые версии мода.
3. При первом запуске Windows x64 Chromium извлекается из JAR автоматически. Дополнительные библиотеки скачивать не требуется.

Сборка: `gradlew.bat build` (Windows) или `./gradlew build` (Linux/macOS). Linux/macOS сервер может работать без браузера; встроенный Chromium включён только для Windows x64 клиентов.

## Обновление 1.30.0

- Общий браузерный дисплей теперь передаёт звук подключённым колонкам всем зрителям; локальный звук дисплея заглушён, аудио не дублируется по колонкам.
- Добавлены поток кадров до 1080p, несколько профилей FPS/качества, ограничение пропускной способности и приоритет аудио.
- Исправлены захват поверхности браузера и вывод видео на проектор.
- Медиа-сессии работают через игровое соединение; версии протоколов требуют обновить сервер и клиентов одновременно.

Подробности: [обновление 1.30](UPDATE-1.30.md), [проверки](VERIFICATION-1.30.md), [английское руководство](GUIDE.en.md).

Некоторые сайты запрещают экспорт медиа или требуют DRM/кодек/авторизацию; ограничения источников не обходятся. Удалённое соединение Porthole и сторонние сайты остаются предметом ручной проверки.

## Сборка и разработка

Проект использует NeoForge ModDevGradle, Java 21 и Gradle Wrapper. Нативный Chromium архив и итоговый JAR хранятся через Git LFS. Зависимости MCEF, JLayer и DNSJava включены в проект согласно их лицензиям; уведомления третьих сторон находятся в `src/main/resources/META-INF/licenses` и `third-party`.

Состояние и контрольная сумма сборки: [VERIFICATION-1.30.json](VERIFICATION-1.30.json). История изменений: [UPDATE-1.30.md](UPDATE-1.30.md).

## English

CustomMusic is a Minecraft multimedia mod with recordable MP3 discs, Internet radio, embedded Chromium, speakers and audio networks, an Engineering Table, a computer, shared web displays and a projector. Game UI and the guide are available in Russian and English.

Install the same [1.30.0 JAR](dist/custommusic-1.21.1-1.30.0.jar) on the Minecraft 1.21.1 / NeoForge 21.1.262 server and every client. Java 21 is required. Windows x64 Chromium natives extract from the JAR on first launch; no separate download is needed. Build with `gradlew.bat build` or `./gradlew build`.

Version 1.30.0 routes shared browser audio to connected speakers, improves browser/display streaming quality and fixes projector output. Update the server and all clients together because media protocol versions changed. DRM and source restrictions are not bypassed. Remote Porthole connectivity and third-party websites still require manual testing.

See [English guide](GUIDE.en.md), [version notes](UPDATE-1.30.md), and [verification report](VERIFICATION-1.30.md).
