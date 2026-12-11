<p align="center">
<img alt="KFIN" src="docs/kfin_logo.png" width="360"/>
</p>

<h3 align="center">Jellyfin для Android TV в стиле Obsidian</h3>
<p align="center"><a href="#english">English</a> | <a href="#russian">Русский</a></p>
<p align="center"><a href="https://www.donationalerts.com/r/kadlex">Поддержать проект</a></p>

<a id="russian"></a>

---

KFIN — независимо устанавливаемый форк [Jellyfin Android TV](https://github.com/jellyfin/jellyfin-androidtv) с интерфейсом на Jetpack Compose. Тёмная тема Obsidian объединяет главную, медиатеки, карточки контента, поиск и плеер: полупрозрачные панели, мягкие обводки, фиолетовые акценты и управление с ТВ-пульта.

Пакет `org.kfin.androidtv` устанавливается отдельно и не заменяет оригинальный Jellyfin.

## Скриншоты

![Главный экран](docs/screenshots/home.png)
![Медиатека](docs/screenshots/library.png)
![Карточка контента](docs/screenshots/details.png)
![Сериал и эпизоды](docs/screenshots/seasons.png)
![Действия с эпизодом](docs/screenshots/episode.png)
![Плеер](docs/screenshots/player.png)
![Меню плеера](docs/screenshots/player_menu.png)
![Поиск и ТВ-клавиатура](docs/screenshots/search.png)
![Онлайн-редактор изображений](docs/screenshots/images.png)

## Возможности

### Интерфейс

- **Главная** — фон выбранного контента, компактный заголовок без подложки, тень текста и светящийся прогресс просмотра. Незаполненные места в ряду дополняются последними добавленными фильмами.
- **Медиатеки** — фильмы, сериалы, музыка, коллекции и избранное в единой сетке постеров. Сортировка по алфавиту, а внутри франшиз — по дате выхода.
- **Карточки контента** — описание, актёры, воспроизведение, внешний плеер, избранное и отметка просмотра. Сезоны и эпизоды открываются внутри карточки сериала.
- **Obsidian** — полупрозрачные капсулы, матовая текстура, мягкие обводки, тени и анимированное выделение.
- **Поиск** — результаты по типам контента, голосовой ввод и встроенная ТВ-клавиатура с русской и английской раскладками.

### Изображения медиа

- Онлайн-поиск постеров, фонов, логотипов и эскизов через провайдеры, настроенные на сервере.
- Предпросмотр, источник, разрешение и язык каждого варианта.
- Фильтр по языку с использованием настроек медиатеки сервера; доступны все найденные языки.
- Выбранное изображение сохраняется на сервере и применяется для всех клиентов.

### Плеер

- Полупрозрачная панель Obsidian с прогрессом, перемоткой, качеством, скоростью, аудио и субтитрами.
- **Direct Play** исходного видео без принудительного транскодирования.
- Выбранные аудиодорожка и субтитры сохраняются между сериями одного сериала.
- Экран **«Очередное»** после завершения эпизода: следующая по порядку серия, таймер 10 секунд и отмена перехода.
- Встроенный **ExoPlayer (Media3)** и поддержка внешних плееров.

## Установка

Скачайте APK из раздела [Releases](https://github.com/kad-lex/kfin-androidtv/releases) и установите его на ТВ или ТВ-бокс. Обновления устанавливаются поверх той же версии пакета.

## Текущий пререлиз

### v0.2.0-rc.49

- Обновлённый интерфейс Obsidian на Compose для главной, медиатек, карточек, поиска и плеера.
- Онлайн-редактор изображений с фильтрацией по языку.
- Собственная ТВ-клавиатура и новая компоновка главной.
- Исправлены Direct Play, продолжение с сохранённой позиции и переход к следующей серии.
- Исправлены отметки просмотра, выбор следующего эпизода и сохранение аудио/субтитров сериала.
- Улучшены навигация с пульта, фокус и оформление меню.

## Сборка

Требования: JDK 21 и Android SDK.

```bash
# Debug
./gradlew :app:assembleDebug -Pjellyfin.version=0.2.0

# Release (требуется keystore, см. signingConfigs в app/build.gradle.kts)
./gradlew :app:assembleRelease -Pjellyfin.version=0.2.0
```

## Платформа и лицензия

- Android 6.0+ (`minSdk 23`), прежде всего Android TV и ТВ-боксы.
- Jellyfin Server 10.9+.
- KFIN основан на Jellyfin Android TV и распространяется по лицензии [GPL 2.0](LICENSE).

---

<a id="english"></a>
<h3 align="center">Jellyfin for Android TV with the Obsidian interface</h3>

KFIN is an independently installable fork of [Jellyfin Android TV](https://github.com/jellyfin/jellyfin-androidtv), rebuilt with Jetpack Compose. The Obsidian dark theme brings the home screen, libraries, media cards, search and player together with translucent panels, soft outlines, purple accents and TV remote navigation.

The `org.kfin.androidtv` package installs separately and does not replace the original Jellyfin app.

[Support the project](https://www.donationalerts.com/r/kadlex)

## Screenshots

![Home screen](docs/screenshots/home.png)
![Library](docs/screenshots/library.png)
![Media card](docs/screenshots/details.png)
![Series and episodes](docs/screenshots/seasons.png)
![Episode actions](docs/screenshots/episode.png)
![Player](docs/screenshots/player.png)
![Player menu](docs/screenshots/player_menu.png)
![Search and TV keyboard](docs/screenshots/search.png)
![Online image editor](docs/screenshots/images.png)

## Features

### Interface

- **Home** — focused-item backdrop, a compact title without a panel, text shadows and a glowing watch-progress bar. Empty slots are filled with recently added movies.
- **Libraries** — movies, series, music, collections and favorites in a consistent poster grid. Alphabetical sorting with release-date ordering within a franchise.
- **Media cards** — details, cast, playback, external player, favorites and watched state. Seasons and episodes live inside the series card.
- **Obsidian** — translucent capsules, a matte texture, soft outlines, shadows and animated focus states.
- **Search** — grouped results, voice input and a built-in TV keyboard with Russian and English layouts.

### Media images

- Find posters, backdrops, logos and thumbnails online through the providers configured on the server.
- Preview each candidate with its source, dimensions and language.
- Filter by language using the server library preference, or browse every available language.
- Applying an image saves it on the server for every client.

### Player

- A translucent Obsidian control panel with progress, seeking, quality, speed, audio and subtitles.
- **Direct Play** of the original video without forced transcoding.
- Audio and subtitle selections are retained across episodes of the same series.
- **Next Up** after an episode finishes: the immediately following episode, a 10-second timer and a cancel action.
- Built-in **ExoPlayer (Media3)** and external player support.

## Installation

Download the APK from [Releases](https://github.com/kad-lex/kfin-androidtv/releases) and install it on your TV or TV box. Updates install over the existing package.

## Current pre-release

### v0.2.0-rc.57

- Updated Compose/Obsidian interface across home, libraries, media cards, search and the player.
- Online image editor with language filtering.
- Built-in TV keyboard and a refreshed home layout.
- English localization for interface labels when the system language is English.
- Fixed Direct Play, resume position and next-episode transitions.
- Fixed server-unavailable and player watched-reporting crashes.
- Fixed Next Up loading, playback controls focus and remote navigation after episode changes.
- Improved menu styling, focus animations and smooth episode/grid scrolling.

## Building

Requirements: JDK 21 and the Android SDK.

```bash
# Debug
./gradlew :app:assembleDebug -Pjellyfin.version=0.2.0

# Release (a keystore is required; see signingConfigs in app/build.gradle.kts)
./gradlew :app:assembleRelease -Pjellyfin.version=0.2.0
```

## Platform and license

- Android 6.0+ (`minSdk 23`), focused on Android TV and TV boxes.
- Jellyfin Server 10.9+.
- KFIN is based on Jellyfin Android TV and is distributed under the [GPL 2.0](LICENSE) license.
