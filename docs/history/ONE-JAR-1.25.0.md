# CustomMusic 1.25.0: один JAR

Minecraft 1.21.1, NeoForge 21.1.262 или совместимая версия ветки 21.1, Java 21. Браузер этого JAR поддерживает **клиент Windows x64**. Выделенный сервер может работать на другой ОС: клиентские библиотеки браузера на нём не запускаются.

1. Замените старый CustomMusic в `mods` одним файлом `custommusic-1.21.1-1.25.0.jar` на сервере и у каждого игрока. Не оставляйте несколько версий одновременно.
2. MCEF, MP3-библиотека и Windows x64 Chromium включены в JAR. При первом запуске браузер автоматически распаковывается в `mods/mcef-libraries/windows_amd64`. Это локальный кэш из JAR, дополнительное скачивание не требуется. Не добавляйте отдельно второй MCEF.
3. Подключите включённый компьютер к телевизору или проектору через Media Cable. В настройках экрана выберите этот компьютер. Для проектора нужен заполненный прямоугольный экран, правильное направление и свободная дистанция 3–32 блока. Максимальный экран — 32×32 блока.
4. Дайте зрителям VIEW на устройства. Откройте на компьютере браузер, музыку или видео, запустите содержимое и нажмите «Начать показ». Передаются настоящие кадры и звук выбранного приложения. Отправитель должен оставаться в игре.
5. В одиночном мире, LAN, на сервере и через Porthole используется **существующее игровое соединение**. Второй видеопорт, 25566, отдельная служба и старые настройки `custommusic-desktop.properties` для этого режима не нужны.

«Связь есть, ожидается первый кадр» означает открытый медиаканал без изображения; проверьте воспроизведение и запуск встроенного браузера. «Показ активен» появляется после отправки кадра. При ошибке проверьте одинаковые JAR, питание, источник и права; переподключитесь и изучите `logs/latest.log` клиента/сервера. Нельзя подтверждать работу двух удалённых зрителей только успешной одиночной проверкой.

Разные компьютеры имеют независимые показы. Cookies, пароли и профиль браузера зрителям не передаются, но всё видимое на показанной странице им доступно: не показывайте личные данные. Прокси браузера и TLS сайтов сохранены. Встроен существующий MCEF/Chromium, а не актуальный системный Google Chrome. Поддержка сайтов и HTML5-медиа зависит от движка, кодеков, авторизации, региона и DRM; обхода DRM нет.

Прямые общие URL, необязательная серверная HTTP-медиатека и необязательный внешний гостевой браузер сохранены как отдельные режимы. Они имеют собственные сетевые требования и не нужны для обычной кнопки «Начать показ». Старые документы про дополнительный видеопорт описывают прежние версии и к этому режиму 1.25.0 не применяются.

## English

Install the same `custommusic-1.21.1-1.25.0.jar` on the server and every client, replacing previous versions. Minecraft 1.21.1, a compatible NeoForge 21.1 build and Java 21 are required. The bundled browser supports **Windows x64 clients**; dedicated servers may use another OS and never initialize the client browser.

MCEF, the MP3 library and Windows x64 Chromium natives are inside the JAR. Natives are automatically extracted to `mods/mcef-libraries/windows_amd64`; no separate download or extra MCEF installation is required. Connect a powered computer to a TV/projector using Media Cable, select that computer and grant VIEW. Open Browser, Music or Video, start playback and click Share screen. Actual captured frames and audio use the existing Minecraft connection in singleplayer, LAN, servers and Porthole; there is no second video port. The sender must stay in game.

Different computers share independently. Viewers receive pixels/audio rather than cookies, passwords or a browser profile, but anything visible on the shared page is visible to them. Browser proxy and website TLS settings are unchanged. Existing Chromium engine, codec, account, region and DRM limits remain; current system Chrome and protected-media support are not added. Direct shared URLs, optional HTTP library publishing and the optional external guest browser keep their separate deployment requirements.
