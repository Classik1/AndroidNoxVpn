# NOX VPN

Самостоятельный Android VPN-клиент (`app.nox.vpn`) на Kotlin и Jetpack Compose с поддержкой двух ядер (**Xray** и **Hiddify**), автоматическим fallback и работой с API-профилями или ручным импортом конфигов.

## Сборка и запуск

Требования: JDK 17+ (проверено на JBR 21), Android SDK 36, Git LFS (для `native/hiddify/hiddify-core.aar`).

1. Подтянуть крупные файлы и настроить ключи/SDK:
   ```bash
   git lfs install
   git lfs pull
   ```
   Указать путь к SDK в `local.properties`. Для релизной подписи скопировать `keystore.properties.example` в `keystore.properties` и заполнить параметры (сам файл, keystore и токены в репо не коммитятся).

2. Подготовить нативные бинарники и собрать debug APK:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\tools\prepare-vpn-native.ps1
   .\gradlew.bat :app:assembleDebug
   ```
   Скрипт скачивает CLI-бинарники с фиксированных релизов и проверяет их SHA-256. Оба ядра вшиваются в APK (`arm64-v8a` / `x86_64`, Android 8.0+), загрузок в рантайме нет. APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Основные возможности

- **Профили и импорт:** вход по никнейму из каталога API (с кешированием и очисткой при `401`) либо импорт одной ссылки (`VLESS` / `Trojan` / `Shadowsocks` / `Mieru`) или JSON (`sing-box` / `Xray`) из буфера обмена. Ручные и API-профили разделены.
- **Цепочка ядер и fallback:** для VLESS / Trojan / SS сначала поднимается Xray v26.11.9 (отдельный процесс + BadVPN `tun2socks`, исключение UID самого приложения от петель) с проверкой HTTPS; при ошибке или таймауте (по умолчанию 20 с) управление передаётся Hiddify. `sing-box` JSON и Mieru идут в Hiddify, `Xray` JSON — в Xray.
- **Настройки ядер:** в разделе *Настройки → Подключение* настраиваются таймаут, MTU, DNS, параметры Mux/XUDP/TUN и сброс настроек ядер. Изменения применяются при следующем подключении.
- **Темы и UI:** системная, светлая, тёмная и полночь; экраны и состояния доступны в `ScreenPreviews.kt` и `NoxConnectControl.kt` без запуска устройства/эмулятора.

## Архитектура

Многомодульный MVVM+ (`gradle/libs.versions.toml` для версий, `res/values/strings.xml` по модулям):

- `:app` — `Activity`, системные разрешения, `AppContainer`.
- `:domain` — чистый Kotlin/JVM: модели, порты, `ImportProfile`, `AutoConnect`.
- `:data` — HTTPS-клиент API, шифрование AES-GCM / Android Keystore (`noBackupFilesDir`), кеш и настройки.
- `:vpn` — `VpnService`, TUN, Xray / Hiddify рантаймы и генерация/валидация конфигов.
- `:uikit` — компоненты Compose, темы и `NoxConnectControl`.
- `:feature:main` — `ViewModel`, UI-state, экраны и навигация.
- `:native:hiddify` — `hiddify-core.aar` (не используется напрямую в `uikit` и экранах).

## API и безопасность

Backend: (FastAPI / SQLite / Docker / Caddy, панель на порту `8443`). Базовый HTTPS-адрес можно задать в `gradle.properties` (`NOX_API_BASE_URL`) или ввести на экране никнейма (только HTTPS, без редиректов).

Никнейм работает как выбор профиля без парольной авторизации. Сессионный токен и конфиги хранятся в зашифрованном файле в Keystore;

## Сторонние компоненты и лицензии

Проект использует [hiddify-core](https://github.com/hiddify/hiddify-core), [sing-box](https://github.com/SagerNet/sing-box), [Xray-core v26.11.9](https://github.com/XTLS/Xray-core/tree/v26.11.9) и [BadVPN tun2socks]
