<div align="center">

<a href="https://git.io/typing-svg"><img src="https://readme-typing-svg.demolab.com?font=Manrope&weight=700&size=38&pause=1000&color=14B8A6&background=FFFFFF00&center=true&vCenter=true&width=700&lines=Menu+Addon" alt="Menu Addon Typing SVG"/></a>

<p>Меню истории проверок для React</p>

<p>
  <a href="https://github.com/react-minecraft/menu-addon/blob/master/LICENSE">
    <img src="https://img.shields.io/github/license/react-minecraft/menu-addon?style=plastic&logo=opensourceinitiative&logoColor=white" alt="License">
  </a>
  <a href="https://github.com/react-minecraft/menu-addon/actions/workflows/build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/react-minecraft/menu-addon/build.yml?branch=master&style=plastic&logo=github&logoColor=white" alt="Build">
  </a>
</p>

<p>
  <a href="https://react-ac.space"><img src="https://img.shields.io/badge/Website-EB2544?style=plastic&logo=googlechrome&logoColor=white" alt="Website"/></a>
  <a href="https://t.me/react_ac"><img src="https://img.shields.io/badge/Telegram-26A5E4?style=plastic&logo=telegram&logoColor=white" alt="Telegram"/></a>
  <a href="https://t.me/react_ac_support"><img src="https://img.shields.io/badge/Support-555555?style=plastic&logo=telegram&logoColor=white" alt="Support"/></a>
</p>

</div>

---

## Что это?

- Аддон для плагина [React](https://github.com/react-minecraft/plugin): открывает меню с игроками и историей их
  проверок.
- Внешний вид меню задаётся шаблонами в `templates/` (`target-selector.yml`, `selected-target.yml`).
- Сообщения — списки действий (`[msg]`, `[bar]`, `[sound]`) с MiniMessage.

## Команды

| Команда | Право |
|---|---|
| `/react menu` | `react.menu.view` (меняется в `settings.permission`) |
| `/react menu suspicious` | То же право, средняя оценка не ниже порога (по умолчанию 50%) |
| `/react menu recent` | То же право, последняя проверка за выбранный период (по умолчанию 15 минут) |
| `/react menu reload` | То же право, что у `/react menu` |

В сборке Bukkit 2.0.0 компас и часы фильтруют очередь, книга вверху сбрасывает фильтр. При перелистывании и обновлении открытого списка режим сохраняется. Старые шаблоны можно оставить и пользоваться командами. Для добавления кнопок в собственный шаблон используйте действия `[open-target-selector] suspicious`, `[open-target-selector] recent` и `[open-target-selector]`.

У стандартных шаблонов очереди и истории один тёмно-серый заголовок без жирного начертания. Уже установленные шаблоны сохраняются. Для ручного обновления достаточно заменить в них строку `title` из соответствующего нового шаблона.

## Повтор PvP на Bukkit

В карточке игрока нажмите ЛКМ по оку Эндера для просмотра последнего боя. ПКМ открывает сохранённый фрагмент до срабатывания проверки. Нужны право меню и `react.menu.replay`. Если игрок вышел, используйте ник в команде.

| Команда | Действие |
|---|---|
| `/react menu replay <ник>` | Последний фрагмент ближнего PvP |
| `/react menu flagged <ник>` | Фрагмент, сохранённый при событии `CheckFlagEvent` |
| `/react menu playback <действие>` | Управление открытым повтором |

| Хотбар | Действие |
|---|---|
| 1, 3 | `back`, `forward` — сдвиг на секунду |
| 2, 4 | `pause` — пауза и углы поворота, `speed` — 1×, ½× или ¼× |
| 5 | `camera` — от лица игрока или со стороны |
| 6, 7 | `prev`, `next` — остановка на предыдущем или следующем попадании |
| 8, 9 | `restart` — сначала, `stop` — закрыть |

Кнопки в чате работают и в режиме наблюдателя. Приседание, урон, телепортация и выход завершают просмотр. Повтор видит только модератор. Его режим игры и координаты не меняются.

Запись начинается при первом подтверждённом попадании по другому игроку. После последнего удара движение пишется ещё до четырёх секунд. По умолчанию в памяти хранится до 15 секунд на каждого из 128 атакующих. Последний бой и отдельный фрагмент по сигналу доступны до пяти минут, пока их не вытеснили новые записи. Сигналы одного игрока за три секунды объединяются. При перезапуске буфер очищается.

Повтор восстанавливает координаты, повороты, смену цели и попадания по данным сервера. Положение между отсчётами интерполируется, углы на паузе показывают последний серверный отсчёт. Модели участников и экипировка условные. Сцена проецируется рядом с наблюдателем в его текущем мире. Блоки, освещение, эффекты и изображение экрана исходного клиента не записываются. Оценка появляется при наличии соответствующей истории у онлайн-игрока.

В `replay.yml` задаются право, скорость, ракурс, тайм-аут, тексты и кнопка. Изменение `seconds` или `max-players` требует перезапуска аддона. Остальные настройки применяются через `/react menu reload`. Слот 45 используется, если он свободен. В собственном шаблоне назначьте действия `[replay]` и `[replay] flagged`.

## Конфиг

```yaml
settings:
  argument-literal: menu        # после смены перезапустите аддон
  permission: react.menu.view
  include-empty-history: false  # показывать игроков без истории
```

React предоставляет аддону только игроков онлайн. Поэтому `listing.only-online: false` в
`templates/target-selector.yml` пока не добавляет офлайн-игроков: аддон сообщит об этом в журнале.
Пороги и заголовки находятся в `templates/target-selector.yml`. Фильтр средней оценки учитывает всю доступную историю. Оба фильтра пропускают игроков без результатов.

```yaml
listing:
  filters:
    minimum-average: 0.50
    recent-minutes: 15
    labels:
      all: "Очередь"
      suspicious: "Проверить"
      recent: "Недавние"
```

В заголовок вставляется `{filter}`, для статических кнопок также доступны `{filter:count}`, `{filter:percent}` и `{filter:minutes}`. Секция `empty-items` принимает те же поля, что и `items`. Она показывается только при пустой выборке и не резервирует слоты в заполненном списке.

## Установка

1. Соберите аддон или скачайте JAR из [GitHub Releases](https://github.com/react-minecraft/menu-addon/releases/latest). Нужен React с API 2.
2. Выберите `ReactMenuAddon-<платформа>-<версия>.jar` и положите его в каталог аддонов React. Для Paper это `plugins/React/addons/`, для Fabric — `config/react/addons/`; для Sponge используйте каталог данных React, а для Minestom передайте путь хосту.
3. Перезапустите сервер или выполните `/react reboot addons`. Конфиг появится в каталоге `addons/menu-addon/`.

## Сборка

Для сборки нужен JDK 25.

```bash
./gradlew build
```

JAR выбранной платформы лежит в `platform/<платформа>/build/libs/` и называется `ReactMenuAddon-<платформа>-<версия>.jar`.

## Лицензия

См. [LICENSE](LICENSE).
