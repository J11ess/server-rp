# server-rp — ресурспак DOPRES

## Скачивание

Публичная ссылка (без авторизации):
```
https://github.com/J11ess/server-rp/releases/download/pack/DOPRES.zip
```
SHA-1: `7a9d00e85d19ea6e039a54dfe3f9cfbb1b158384` (921 404 байта)
Внутри `pack.mcmeta` описание: `DOPRES`.

## Плагин ServerRP 2.1.0

* при входе сам предлагает пак — но только если актуальной версии у игрока нет;
* `/rp` — личная кликабельная ссылка на скачивание;
* `/rp apply` — принудительно отправить запрос (тоже пропускается, если пак уже стоит);
* `/rp reload` — перечитать конфиг (право `serverrp.admin`).

Отметка «пак установлен» пишется в `plugins/ServerRP/data.yml` в виде `installed.<uuid>: <sha1>`
по событию `SUCCESSFULLY_LOADED`. Пока хеш в конфиге совпадает — повторной закачки не будет.

Исходники в `ServerRP/`, готовый jar — `ServerRP-2.1.0.jar`.
