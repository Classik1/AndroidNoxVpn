# NOX VPN

VPN-клиент для Android на Xray и Hiddify. Android 8.0+, ARM64 и x86_64.

Серверы можно получать из [NOX VPN API](../NOX%20VPN%20API/README.md)
или добавлять вручную из буфера обмена. Поддерживаются ссылки
VLESS, Trojan, Shadowsocks, Mieru и конфиги Xray / sing-box в JSON.
Подписок по URL пока нет.

## Как пользоваться

1. Указать адрес API и никнейм, созданный в панели.
2. Выбрать сервер и нажать подключение.
3. Подтвердить разрешение Android на VPN.

Без API можно выбрать «Продолжить с буфером обмена» и импортировать свой конфиг.
Ручные конфиги сохраняются при смене профиля.

Для VLESS, Trojan и Shadowsocks сначала используется Xray. Если подключение
не удалось, приложение пробует Hiddify. Резервное ядро и время ожидания
настраиваются. Xray JSON работает через Xray, sing-box JSON и Mieru — через Hiddify.
Hiddify не поддерживает XHTTP.

В настройках есть темы оформления, DNS, MTU и параметры обоих ядер.
Настройки подключения применяются при следующем запуске VPN.

## Приложения вне VPN

«Настройки → Исключения VPN и обновления». Отмеченные приложения используют
обычный интернет. После изменения списка нужно переподключиться.
Исключения работают с обоими ядрами.

В списке отображаются приложения с ярлыком запуска. Приложения с общим UID
исключаются вместе. При включённой в Android блокировке соединений без VPN
исключённые приложения могут остаться без интернета.

## Сборка

Нужны JDK 17+ и Android SDK 36. Путь к SDK задаётся в `local.properties`.
Для Hiddify AAR используется Git LFS.

```powershell
git lfs install
git lfs pull
powershell -ExecutionPolicy Bypass -File .\tools\prepare-vpn-native.ps1
.\gradlew.bat :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.
Пакет: `app.nox.vpn`. Ядра входят в APK; их хеши проверяются при сборке.

Адрес API можно задать в `gradle.properties` или в самом приложении:

```properties
NOX_API_BASE_URL=https://api.your-domain.tld
```

Для release-сборки скопировать `keystore.properties.example` в
`keystore.properties` и указать свой ключ подписи. Ключ, пароли и конфиги
с доступом к серверам не должны попадать в Git.

## Обновления

Приложение проверяет стабильные релизы `Classik1/AndroidNoxVpn` при запуске,
не чаще раза в сутки. Проверку можно отключить или запустить вручную.
Скачивание и установка — по нажатию, с подтверждением Android.
Проверяются SHA-256, имя пакета, versionCode и сертификат подписи.
Release-APK не установится поверх debug-сборки с другим ключом.

Для публикации используется `.github/workflows/release.yml`.
В GitHub Environment `release` нужны секреты:

- `NOX_KEYSTORE_BASE64`
- `NOX_STORE_PASSWORD`
- `NOX_KEY_ALIAS`
- `NOX_KEY_PASSWORD`

Перед выпуском увеличить `versionName` и `versionCode` в `app/build.gradle.kts`
и отправить тег `vMAJOR.MINOR.PATCH`, совпадающий с версией.
Workflow публикует `nox-universal.apk`. Обновлятору нужен SHA-256 digest
этого файла в GitHub Releases. Для новых версий нужно использовать тот же ключ подписи.

## Устройство проекта

- `app` — запуск приложения и системные разрешения.
- `domain` — модели и логика подключения.
- `data` — API, хранение профилей и настроек.
- `vpn` — VPN-сервис, ядра и конфиги.
- `feature/main` — экраны и ViewModel.
- `uikit` — тема и общие UI-компоненты.
- `native/hiddify` — AAR Hiddify.

Зависимости находятся в `gradle/libs.versions.toml`.
Заметки по интерфейсу — в [docs/DESIGN.md](docs/DESIGN.md).
Превью экранов — в `feature/main/src/main/java/app/nox/vpn/feature/main/ScreenPreviews.kt`.

## Проверки

```powershell
.\gradlew.bat :domain:test :vpn:testDebugUnitTest :feature:main:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug
```

Для проверки подключения нужен рабочий конфиг и Android-устройство.

## Что стоит знать

- Никнейм в API — выбор профиля, а не пароль. Зная его, можно получить конфиги.
- Профили хранятся зашифрованными через Android Keystore. Аналитики нет.
- Для API нужен HTTPS с доверенным сертификатом.
- При недоступном API используется кеш. Ответ 401 очищает API-сеанс и его конфиги.
- Удаление профиля в API не отзывает VPN-ключи на самих серверах.
- При переключении ядер туннель пересоздаётся. Для блокировки интернета вне VPN
  есть системные настройки Always-on и «Блокировать соединения без VPN».
- Смена Wi-Fi на мобильную сеть может прервать уже открытые соединения.

## Сторонние компоненты

- [Hiddify](https://github.com/hiddify/hiddify-core)
- [sing-box](https://github.com/SagerNet/sing-box)
- [Xray](https://github.com/XTLS/Xray-core/tree/v26.11.9)
- [BadVPN tun2socks](https://github.com/XTLS/badvpn/tree/e68480088a48c8930d29f54e30e9d6deaaf32c47)

Лицензии и сведения о бинарниках: `vpn/src/main/assets/licenses/vpn/`.
При распространении сборок нужно соблюдать лицензии включённых компонентов.
