# Сахарок — iOS-клиент AAPS (форк obninsk495)

Основа: AAPS 4.0.1, официальный iOS AAPSClient. Версия остаётся 4.0.1, совместимость с AAPS на телефоне ребёнка не меняется.

## Изменения форка

### Сборка 2 (11.12.2026)
- Работа в фоне: `UIBackgroundModes = audio` и `BackgroundKeepAlive` в `ios/app/Shared/ClientApp.swift` — беззвучный аудио-цикл (как в xDrip4iOS и LoopFollow). Соединение с Nightscout не засыпает: тревоги Nightscout звучат в свёрнутом приложении, сахар при открытии свежий сразу.
- Метка батареи телефона ребёнка: «Телефон» вместо «ЗАГРУЗ» (`core/ui/src/androidMain/res/values-ru-rRU/strings.xml`, `uploader_short`).
- Название под иконкой: «Сахарок» (`CFBundleDisplayName` таргета AAPSClient).

### Сборка 1 (09.12.2026)
- Workflow `.github/workflows/build-ios-unsigned.yml`: неподписанный .ipa на macos-15-intel, для установки через Sideloadly.

## Ограничения
- Работа в фоне не переживает смахивание приложения из переключателя и перезагрузку айфона — после них приложение нужно открыть.
- Подпись бесплатного Apple ID действует 7 дней; продлевается Sideloadly.
- Код дозирования не изменён.
