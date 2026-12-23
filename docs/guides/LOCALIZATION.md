# Локализация / Localization

Игровые тексты находятся в `src/main/resources/assets/custommusic/lang/ru_ru.json` и `en_us.json`. Наборы ключей должны совпадать.

Новые экраны используют `Component.translatable`. Старые строковые API (статусы, Swing-выбор файла, исключения) используют `Texts.tr`. Серверные статусы передают `Texts.mark` и разрешаются `Texts.resolve` на клиенте, чтобы язык одного игрока не менял сообщения другого.

Ключи `legacy.custommusic.m000`…`m176` соответствуют перенесённым существующим текстам. Содержимое пользовательских треков, имена сетей, URL и веб-страницы являются данными и не переводятся автоматически. Технические имена Java-исключений и идентификаторы остаются стандартными.

Game UI text is localized in matching Russian/English dictionaries. Use `Component.translatable` for components, `Texts.tr` for string-only client APIs, and marked status strings at the server/client boundary. User data and website content are not automatically translated. `LocalizationCoverageTest` checks key parity, English values and the absence of hardcoded Russian literals in production Java.
