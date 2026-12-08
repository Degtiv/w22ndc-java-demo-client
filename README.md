# W22NDC Java API Client

Библиотека для управления W22NDC из Java 21 через публичный HTTP API v2. Java-программа отдаёт приказы. Чтобы видеть игру, подключите [JavaScript-демоклиент](https://github.com/Degtiv/w22ndc-demo-client) по коду наблюдателя к той же комнате.

## Запуск примера

Скачайте [JAR из последнего выпуска](https://github.com/Degtiv/w22ndc-java-demo-client/releases/latest).

```sh
java -jar w22ndc-java-demo-client-0.0.28-01.jar recon
```

Пример создаёт «Разведку» на `https://w22ndc.sknt.ru`, печатает код наблюдателя и отправляет разведчик на два метра вперёд по оси X. В JavaScript-клиенте выберите «Войти по коду» и введите напечатанный код. Комната остаётся доступной после завершения примера до истечения срока хранения на сервере.

Передайте второй аргумент для другого сервера. Команды `version` и `rooms` читают версию сервера и список открытых комнат. Флаг `--version` выводит версию JAR.

## Подключение из Java

Добавьте JAR в classpath. Он включает Jackson, которым представлены ответы сервера и тела приказов. Для сборки из исходников выполните `mvn -B package`.

```java
import dev.w22ndc.demo.W22ndcClient;

var client = new W22ndcClient();
var room = client.createCampaign("recon");
System.out.println("Код наблюдателя: " + room.observationCode());

var scout = client.locators(room).path("locators").path(0).asText();
var view = client.observe(room, scout);
var position = view.path("locator").path("position");
long order = client.move(room, scout, position.path("x").asDouble() + 2,
    position.path("y").asDouble(), null);
```

Читайте `orderResult(room, order)` после отправки приказа. Ответ 404 возможен, пока итог ещё не записан. `sendOrder` принимает JSON-объект по [игровому контракту](https://w22ndc.sknt.ru/api/), а `workshopAction` отправляет действия мастерской. Остальные методы поддерживают FFA, «Поиск артефакта», вход по коду, просмотр слотов, смену команды, выход и бесшовный переход кампании.

Токен хранится в объекте `Room`. Для просмотра передавайте код наблюдателя. Для входа соперника используйте `room.roomCode()`. Повторяйте запрос входа с прежним UUID только при повторе той же операции. Методы синхронные и используют HTTP.

Теги имеют формат `v<версия сервера>-<ревизия>`. У этого выпуска версия сервера `0.0.28` и ревизия `01`. [Общие правила версионирования](https://github.com/Degtiv/w22ndc/blob/main/docs/artifact-versioning.md).
