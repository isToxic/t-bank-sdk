# T-Bank Invest API SDK

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://www.java.com/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.x-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![gRPC](https://img.shields.io/badge/gRPC-1.83.x-blue.svg)](https://grpc.io/)
[![License](https://img.shields.io/badge/License-Apache%202.0-green.svg)](LICENSE)
[![](https://jitpack.io/v/isToxic/t-bank-sdk.svg)](https://jitpack.io/#isToxic/t-bank-sdk)

Готовый к использованию SDK для **TINKOFF INVEST API**. Библиотека объединяет **gRPC-** и **REST-клиенты**, сгенерированные из официальных контрактов `.proto` и `OpenAPI`, и предоставляет их как Spring-бины через механизм авто-конфигурации.

## 🚀 Возможности

SDK автоматически:

1. Генерирует gRPC-стабы всех сервисов TINKOFF INVEST API (Instruments, MarketData, Orders, Operations, Sandbox, StopOrders, Users, а также stream-сервисы)
2. Генерирует REST-клиенты из OpenAPI-спецификации TINKOFF INVEST API (`tinkoff-swagger.yaml`)
3. Регистрирует все стабы и API-клиенты как Spring-бины через `@AutoConfiguration`
4. Настраивает gRPC-каналы и HTTP-клиент (Apache HttpClient 5) с оптимальными пулами соединений и таймаутами
5. Позволяет независимо включать и отключать gRPC- и REST-части

## 📦 Подключение

### 1. Настройка репозитория (GitHub Packages)

Добавьте в `build.gradle.kts`:

    repositories {
        mavenCentral()
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/isToxic/t-bank-sdk")
            credentials {
                username = project.findProperty("gpr.user") as String? ?: System.getenv("GITHUB_ACTOR")
                password = project.findProperty("gpr.token") as String? ?: System.getenv("GITHUB_TOKEN")
            }
        }
    }

### 2. Добавление зависимости

    dependencies {
        implementation("com.github.isToxic:t-bank-sdk:1.0.1")
    }

Все необходимые транзитивные зависимости (`spring-boot-starter-grpc-client`, `spring-boot-starter-web`, `httpclient5`, `protobuf-java`, `grpc-*`, `jackson-datatype-jsr310`, `jackson-databind-nullable`, `jakarta.annotation-api`, `resilience4j-circuitbreaker`, `resilience4j-ratelimiter`, `resilience4j-micrometer`) подтягиваются автоматически.

## ⚙️ Настройка

### Обязательные properties

В `application.yml`:

    platforms:
      t-bank:
        token: ${T_BANK_TOKEN}   # Bearer-токен (обязателен)
        mode: prod               # prod (по умолчанию) или sandbox

Токен обязателен, а адрес сервиса можно не указывать: по умолчанию SDK работает с боевым контуром `prod`.

#### Контракт REST-свойств

Свойства `platforms.t-bank.mode`, `platforms.t-bank.url` и `platforms.t-bank.token` читаются через `@ConfigurationProperties` в классе `TinkoffProperties` (prefix = `platforms.t-bank`). Это даёт IDE-подсказки и явно документирует контракт:

| Свойство                 | Тип      | Описание                                                              |
| ------------------------ | -------- | --------------------------------------------------------------------- |
| `platforms.t-bank.mode`  | `TinkoffMode` | Режим: `PROD` (по умолчанию) или `SANDBOX`; в конфигурации допускается любой регистр, пустое значение = `PROD` |
| `platforms.t-bank.url`   | `String` | Собственный базовый URL REST-эндпоинта; если задан, `mode` игнорируется |
| `platforms.t-bank.token` | `String` | Bearer-токен (инжектируется в `ApiClient`)                             |

Адреса режимов фиксированы:

| Режим     | REST-адрес                                          | gRPC-адрес                                 |
| --------- | --------------------------------------------------- | ------------------------------------------ |
| `prod`    | `https://invest-public-api.tinkoff.ru/rest`         | `invest-public-api.tinkoff.ru:443`         |
| `sandbox` | `https://sandbox-invest-public-api.tinkoff.ru/rest` | `sandbox-invest-public-api.tinkoff.ru:443` |

#### Приоритет источников адреса

Эффективный адрес сервиса определяется в таком порядке (сверху вниз — от высшего приоритета к низшему):

1. Явный gRPC-таргет `spring.grpc.client.channel.t-bank.target` — относится только к gRPC и всегда переопределяет остальные источники.
2. `platforms.t-bank.url` — собственный адрес: используется для REST без изменений и по нему выводится gRPC-адрес (`host:port`).
3. `platforms.t-bank.mode` — `prod` или `sandbox`: задаёт адреса обоих транспортов.
4. Значение по умолчанию — режим `prod`.

Программная настройка (`TinkoffProperties.builder()`, конструкторы и сеттеры) подчиняется тому же правилу: непустой `url` переопределяет `mode`.

    // режим по умолчанию (prod) + токен
    TinkoffProperties props = new TinkoffProperties("t-bank-token");

    // явный режим
    TinkoffProperties props = new TinkoffProperties(TinkoffMode.SANDBOX, "t-bank-token");

    // собственный адрес через builder
    TinkoffProperties props = TinkoffProperties.builder()
        .url("https://gateway.example.com/invest")
        .token("t-bank-token")
        .build();

Конструктор `TinkoffProperties(String url, String token)` и константа `TinkoffProperties.DEFAULT_URL` сохранены для обратной совместимости; вместо `DEFAULT_URL` предпочтительны `TinkoffMode.PROD.restBaseUrl()` и `TinkoffMode.SANDBOX.restBaseUrl()`.

Нормализация и валидация `platforms.t-bank.url`:

- обрамляющие пробелы и закрывающие слэши отбрасываются, остальная часть адреса сохраняется ровно в заданном виде;
- схема обязана быть `http` или `https`, хост — корректным DNS-именем или IPv6-литералом, порт — числом в диапазоне `0..65535`;
- пустое или пробельное значение трактуется как «адрес не задан», поэтому применяется `mode`;
- некорректное значение приводит к ошибке старта с полным именем свойства в сообщении, например `platforms.t-bank.url must be an absolute URL with scheme http or https, but was 'invest-public-api.tinkoff.ru/rest' (missing scheme)`.

> **Важно:** `platforms.t-bank.token` обязателен. SDK проверяет его на старте (fail-fast в `TinkoffProperties.validate()`), поэтому при пустом или отсутствующем токене приложение не запустится с сообщением `platforms.t-bank.token must be configured (non-blank)`, а не упадёт при первом запросе к API. Храните токен в переменных окружения или секретном хранилище, но не в репозитории.

#### Контракт gRPC-канала

Все gRPC-конфиги используют `@ImportGrpcClients(target = "t-bank", ...)`. Канал с именем `t-bank` настраивается автоматически по `platforms.t-bank.mode` (или `platforms.t-bank.url`), поэтому вручную указывать его не нужно. При необходимости адрес задаётся явно — такое значение имеет наивысший приоритет:

    spring:
      grpc:
        client:
          channel:
            t-bank:
              target: static://invest-public-api.tinkoff.ru:443

Где:
- `t-bank` — имя канала, которое используется как `target` в `@ImportGrpcClients`
- `target` — адрес gRPC-сервера (формат Spring Cloud gRPC `static://host:port`)

Значение по умолчанию регистрируется `EnvironmentPostProcessor` как источник свойств с наименьшим приоритетом, поэтому любое явное свойство потребителя его переопределяет.

### Отключение отдельных частей

SDK подключается исключительно через механизм auto-configuration, поэтому части отключаются стандартным свойством Spring Boot `spring.autoconfigure.exclude`:

    spring:
      autoconfigure:
        exclude:
          - is.toxic.tbank.sdk.rest.TinkoffApiConfig          # REST API-клиенты
          - is.toxic.tbank.sdk.rest.TinkoffRestClientConfig   # RestClient (нужен для REST)
          - is.toxic.tbank.sdk.resilience.TinkoffResilience4jConfig
          - is.toxic.tbank.sdk.resilience.TinkoffResilienceMetricsAutoConfiguration

Доступны для исключения все 14 конфигураций из [`AutoConfiguration.imports`](src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports): две REST (`TinkoffApiConfig`, `TinkoffRestClientConfig`), две resilience (`TinkoffResilience4jConfig`, `TinkoffResilienceMetricsAutoConfiguration`) и 10 конфигураций gRPC-клиентов `is.toxic.tbank.sdk.proto.*GrpcClientsConfig` — их можно исключать по одной, если конкретный сервис не используется.

> **Важно:** при исключении `TinkoffResilience4jConfig` `RestClient` собирается без retry / rate-limit / circuit-breaker, а свойства `platforms.t-bank.resilience.*` перестают применяться.

### Рубильники (Resilience4j)

SDK включает **Circuit Breaker** и **Rate Limiter** на основе [Resilience4j](https://resilience4j.readme.io/), которые применяются ко всем REST-вызовам `ApiClient` автоматически через `ClientHttpRequestInterceptor`.

#### Официальные лимиты TINKOFF INVEST API

Лимиты зависят от грейда пользователя (определяется по количеству и проценту исполнения заявок за 30 дней). Полная таблица: [tinkoff.github.io/investAPI/limits](https://tinkoff.github.io/investAPI/limits/).

| Сервис              | gRPC (запросов/мин) | REST (запросов/мин) |
| ------------------- | ------------------- | ------------------- |
| Instruments         | 200                 | 100                 |
| Users               | 100                 | 50                  |
| Operations          | 200                 | 100                 |
| MarketData          | 300                 | 150                 |
| StopOrders          | 50                  | 25                  |
| Sandbox             | 200                 | 100                 |
| Orders              | 100                 | 50                  |
| Orders / postOrder  | 300                 | 150                 |
| Orders / cancelOrder| 100                 | 50                  |
| Operations / report | 5                   | —                   |
| IP-потолок          | 1000                | 1000                |

Также есть ограничения на активные stream-соединения (до 16 для грейда 4–5, не ограничено для 5) и 300 одновременных подписок на свечи/стаканы/МДС в одном стриме сервиса котировок.

#### Настройка по умолчанию

По умолчанию SDK использует значения, соответствующие официальным REST-лимитам TINKOFF INVEST API (запросов/мин) и порогу срабатывания circuit breaker 50% ошибок:

| Сервис      | Лимит REST (запросов/мин) | Circuit Breaker (порог 50% ошибок, минимум 10 вызовов, `open state` 30 с, скользящее окно 20 вызовов) |
| ----------- | ------------------------- | ------------------------------------------------------------ |
| instruments | 100                       | 50% / 10 / 30 с / окно 20                                   |
| users       | 50                        | 50% / 10 / 30 с / окно 20                                   |
| operations  | 100                       | 50% / 10 / 30 с / окно 20                                   |
| marketdata  | 150                       | 50% / 10 / 30 с / окно 20                                   |
| stoporders  | 25                        | 50% / 10 / 30 с / окно 20                                   |
| sandbox     | 100                       | 50% / 10 / 30 с / окно 20                                   |
| orders      | 50                        | 50% / 10 / 30 с / окно 20                                   |
| signal      | 50                        | 50% / 10 / 30 с / окно 20                                   |

#### Кастомизация

Лимиты настраиваются под каждый сервис отдельно через `platforms.t-bank.resilience.services.<name>.*`. Карта `services` **мерджится с дефолтами**: достаточно указать только нужные сервисы и только нужные поля — остальные значения останутся дефолтными. Некорректные значения приводят к ошибке старта с указанием полного пути свойства (например `platforms.t-bank.resilience.services.instruments.rate-limiter.limit-for-period must be positive, but was 0`).

    platforms:
      t-bank:
        url: https://invest-public-api.tinkoff.ru/rest
        token: ${T_BANK_TOKEN}
        resilience:
          services:
            instruments:
              rate-limiter:
                limit-for-period: 200              # под грейд 2 для Instruments
                limit-refresh-period-minutes: 1
                timeout-seconds: 5
              circuit-breaker:
                failure-rate-threshold: 50.0
                minimum-number-of-calls: 10
                wait-duration-in-seconds: 30
                sliding-window-size: 20
            orders:
              rate-limiter:
                limit-for-period: 150              # под postOrder

#### Mapping URL → сервис

По умолчанию interceptor сопоставляет путь запроса к сервису по префиксу:

| Префикс пути   | Сервис      |
| -------------- | ----------- |
| `/instruments` | instruments |
| `/marketdata`  | marketdata  |
| `/operations`  | operations  |
| `/orders`      | orders      |
| `/sandbox`     | sandbox     |
| `/users`       | users       |
| `/stoporders`  | stoporders  |
| `/signal`      | signal      |

Каноническое имя свойства — `platforms.t-bank.resilience.path-mapping`; карта мерджится с дефолтной, поэтому достаточно указать только новые префиксы:

    platforms:
      t-bank:
        resilience:
          path-mapping:
            "/custom/instruments": "instruments"

Запросы, путь которых не совпал ни с одним префиксом, выполняются без retry / rate-limit / circuit-breaker.

#### Использование в коде

Компоненты resilience применяются автоматически ко всем REST-вызовам `ApiClient` через `ClientHttpRequestInterceptor`. При необходимости их можно использовать вручную: circuit breaker'ы и rate limiter'ы доступны через типизированные контейнеры [`TinkoffCircuitBreakers`](src/main/java/is/toxic/tbank/sdk/resilience/TinkoffCircuitBreakers.java) и [`TinkoffRateLimiters`](src/main/java/is/toxic/tbank/sdk/resilience/TinkoffRateLimiters.java), где ключ — имя сервиса:

    @Service
    @RequiredArgsConstructor
    public class InstrumentsFacade {

        private final TinkoffCircuitBreakers circuitBreakers;
        private final TinkoffRateLimiters rateLimiters;
        private final InstrumentsServiceApi instrumentsServiceApi;

        public BondsResponse getBonds() {
            CircuitBreaker cb = circuitBreakers.get("instruments");
            RateLimiter rl = rateLimiters.get("instruments");
            Supplier<BondsResponse> supplier = Decorators.ofSupplier(
                () -> instrumentsServiceApi.bonds(new BondsRequest())
            )
            .withCircuitBreaker(cb)
            .withRateLimiter(rl)
            .get();
            return supplier.get();
        }
    }

### Мониторинг и метрики

SDK экспортирует метрики resilience-компонентов в Micrometer через [`TinkoffResilienceMetricsAutoConfiguration`](src/main/java/is/toxic/tbank/sdk/resilience/TinkoffResilienceMetricsAutoConfiguration.java). Сама библиотека actuator не требует: конфигурация активна только при наличии `MeterRegistry` в classpath. Для получения метрик добавьте стартеры в приложение:

**Prometheus:**
```kotlin
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")
}
```

**Доступные метрики** (имена соответствуют соглашению `resilience4j-micrometer`):

| Метрика | Тип | Теги | Описание |
|---------|-----|------|----------|
| `resilience4j.circuitbreaker.calls` | Timer | `name`, `kind=successful\|failed\|ignored` | Число и длительность вызовов |
| `resilience4j.circuitbreaker.not.permitted.calls` | Counter | `name`, `kind=not_permitted` | Вызовы, отклонённые открытым рубильником |
| `resilience4j.circuitbreaker.state` | Gauge | `name`, `state=closed\|open\|half_open\|...` | `1` у активного состояния, иначе `0` |
| `resilience4j.circuitbreaker.buffered.calls` | Gauge | `name`, `kind=failed\|successful` | Вызовы в sliding window |
| `resilience4j.circuitbreaker.slow.calls` | Gauge | `name`, `kind=failed\|successful` | Медленные вызовы |
| `resilience4j.circuitbreaker.failure.rate` | Gauge | `name` | Доля неудачных вызовов, % |
| `resilience4j.circuitbreaker.slow.call.rate` | Gauge | `name` | Доля медленных вызовов, % |
| `resilience4j.ratelimiter.available.permissions` | Gauge | `name` | Оставшиеся разрешения в текущем периоде |
| `resilience4j.ratelimiter.waiting_threads` | Gauge | `name` | Потоки, ожидающие разрешения |

Тег `name` равен `tinkoff-<service>` (значение формирует `TinkoffResilience4jConfig.registryKey`), например `tinkoff-instruments`. Пример запроса: `/actuator/metrics/resilience4j.circuitbreaker.calls?tag=name:tinkoff-instruments`; в Prometheus-формате метрики доступны на `/actuator/prometheus`.

> **Примечание:** если `MeterRegistry` отсутствует, метрики не регистрируются, но контекст стартует корректно и retry / rate-limit / circuit-breaker продолжают работать.

## 🔑 Токены: дефолтный и на каждый запрос

SDK поддерживает оба способа авторизации одновременно: дефолтный токен из конфигурации остаётся основным, а токен конкретного запроса переопределяет его только для этого вызова.

Правило выбора токена (по убыванию приоритета): **явный токен вызова → токен текущего запроса (скоуп) → дефолтный токен** (`platforms.t-bank.token` или бин `TinkoffTokenProvider`).

За него отвечает пакет `is.toxic.tbank.sdk.auth`:

| Класс | Назначение |
|---|---|
| `TinkoffRequestTokens` | токен текущего запроса: `use(token)` (try-with-resources), `call(token, …)`, `run(token, …)`, `currentToken()`, `clear()` |
| `TinkoffTokenProvider` | функциональный интерфейс источника дефолтного токена; собственный бин переопределяет `platforms.t-bank.token` |
| `TinkoffTokenResolver` | единое правило выбора токена для REST и gRPC; можно переопределить своим бином |
| `TinkoffRestApiClientFactory` | `ApiClient` под нужный токен: `apiClient(token)`, `apiClient(provider)`, `defaultApiClient()`, `withToken(token, action)` |
| `TinkoffGrpcTokens` | явный токен gRPC-вызова: `withToken(stub, token)`, `withToken(CallOptions, token)`, ключ `TOKEN_KEY` |
| `TinkoffAuthorizationInterceptor` | глобальный gRPC-интерцептор: добавляет `authorization: Bearer <токен>` к каждому вызову |

### REST — дефолтный токен (как раньше)

Бины SDK внедряются и вызываются без изменений:

    @Service
    @RequiredArgsConstructor
    public class UsersFacade {

        private final UsersServiceApi usersServiceApi;

        public List<V1Account> accounts() {
            return usersServiceApi.usersServiceGetAccounts(new V1GetAccountsRequest()).getAccounts();
        }
    }

`ApiClient` получает токен через резолвер (`apiClient.setBearerToken(tokenResolver::resolveToken)`), поэтому значение по умолчанию читается на каждый запрос, а не один раз при старте.

### REST — токен на каждый запрос

Одиночный вызов под своим токеном:

    V1GetAccountsResponse response = TinkoffRequestTokens.call(accountToken, () ->
            usersServiceApi.usersServiceGetAccounts(new V1GetAccountsRequest()));

Блок вызовов под одним токеном (токен снимается автоматически):

    try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use(accountToken)) {
        usersServiceApi.usersServiceGetAccounts(new V1GetAccountsRequest());
        ordersServiceApi.ordersServiceGetOrders(new V1GetOrdersRequest());   // тот же токен
    }

Клиент, жёстко привязанный к токену (удобно для пулов потоков, очередей и асинхронных задач):

    @Service
    @RequiredArgsConstructor
    public class AccountApiFactory {

        private final TinkoffRestApiClientFactory apiClients;

        public OperationsServiceApi apiFor(String token) {
            return new OperationsServiceApi(apiClients.apiClient(token));
        }
    }

Клиент с обновляемым токеном (Vault, OAuth2, ротация) — токен читается перед каждым запросом:

    ApiClient rotating = apiClients.apiClient(tokenStore::current);

Одиночный запрос временным токеном без хранения клиента:

    PortfolioResponse portfolio = apiClients.withToken(temporaryToken, client ->
            new OperationsServiceApi(client).operationsServiceGetPortfolio(request));

### gRPC — токен на каждый запрос

Явный токен одного вызова (работает со всеми четырьмя типами стабов):

    BondsResponse bonds = TinkoffGrpcTokens
            .withToken(instrumentsStub, accountToken)
            .bonds(InstrumentsRequest.getDefaultInstance());

Блок вызовов под одним токеном — обычные бины-стабы следуют скоупу:

    try (TinkoffRequestTokens.Scope ignored = TinkoffRequestTokens.use(accountToken)) {
        instrumentsStub.bonds(InstrumentsRequest.getDefaultInstance());
        marketDataStub.candles(candlesRequest);   // тот же токен
    }

Явный токен вызова важнее скоупа: стаб,obtенный из `TinkoffGrpcTokens.withToken(...)`, внутри чужого скоупа отправит свой токен.

### Свойства авторизации

| Свойство | Тип | По умолчанию | Назначение |
|---|---|---|---|
| `platforms.t-bank.token` | `String` | — (обязательно) | дефолтный Bearer-токен |
| `platforms.t-bank.grpc.auth-enabled` | `boolean` | `true` | автоматически добавлять `authorization` к gRPC-вызовам |

При `platforms.t-bank.grpc.auth-enabled=false` интерцептор не регистрируется (заголовок можно ставить самостоятельно, например через `CallCredentials`); REST-авторизация и скоупы токенов продолжают работать.

### Динамический дефолтный токен

Собственный бин `TinkoffTokenProvider` заменяет `platforms.t-bank.token` как источник значения по умолчанию:

    @Bean
    public TinkoffTokenProvider rotatingToken(TokenStore store) {
        return store::current;
    }

Собственный бин `TinkoffTokenResolver` полностью подменяет правило выбора токена.

### Гарантии и ограничения

- Приоритет токена: вызов → скоуп → дефолт; вложенные скоупы работают как стек, после `close()` прежнее значение восстанавливается.
- Скоуп привязан к текущему потоку. Для асинхронных колбэков, стримов и реактивных цепочек передавайте токен явно: `TinkoffGrpcTokens.withToken`, `apiClient(token)`, `withToken(...)`.
- Пустой или пробельный токен приводит к `IllegalArgumentException` (`scoped token must be configured (non-blank)`, `platforms.t-bank.token must be configured (non-blank)`) — запрос без `Authorization` не уходит.
- Значение токена не попадает в `toString()` бинов и в тексты ошибок.
- Если приложение само проставило `authorization` в gRPC-метаданных, интерцептор не перезаписывает этот заголовок.

## 💡 Примеры использования

### gRPC — блокирующий клиент

    @Service
    public class InstrumentsFacade {

        private final InstrumentsServiceGrpc.InstrumentsServiceBlockingStub instrumentsStub;

        public InstrumentsFacade(InstrumentsServiceGrpc.InstrumentsServiceBlockingStub instrumentsStub) {
            this.instrumentsStub = instrumentsStub;
        }

        public BondsResponse getBonds() {
            return instrumentsStub.bonds(InstrumentsRequest.getDefaultInstance());
        }
    }

### gRPC — асинхронный клиент и стримы

Все четыре типа стабов (`BlockingStub`, `BlockingV2Stub`, `FutureStub`, `Stub`) зарегистрированы как отдельные бины:

    @Service
    @RequiredArgsConstructor
    public class MarketDataStreamFacade {

        private final MarketDataStreamServiceGrpc.MarketDataStreamServiceStub streamStub;

        public void subscribe(StreamObserver<MarketDataResponse> observer) {
            StreamObserver<MarketDataRequest> requestObserver = streamStub.marketDataStream(observer);
            // ... подписки
        }
    }

### REST — OpenAPI-клиент

Каждый сервис TINKOFF INVEST API доступен как отдельный Spring-бин:

    @Service
    @RequiredArgsConstructor
    public class OperationsFacade {

        private final OperationsServiceApi operationsServiceApi;

        public PortfolioResponse getPortfolio(String accountId) {
            return operationsServiceApi.operationsServiceGetPortfolio(
                new V1PortfolioRequest().accountId(accountId)
            );
        }
    }

Все API-клиенты внедряются без дополнительной настройки: `InstrumentsServiceApi`, `MarketDataServiceApi`, `OrdersServiceApi`, `OperationsServiceApi`, `SandboxServiceApi`, `StopOrdersServiceApi`, `UsersServiceApi`, `SignalServiceApi`.

## 🛠 Требования

- **Java**: 25+
- **Spring Boot**: 4.1.x
- **gRPC**: 1.83.x
- **Protobuf**: 4.35.x

## 🔧 Сборка и публикация (для контрибьюторов)

    ./gradlew clean build

Сборка и тесты выполняются в CI: [`.github/workflows/ci.yml`](.github/workflows/ci.yml) запускает `./gradlew build` на JDK 25 при push в `main`/`master`/`develop` и для pull request'ов; при падении сборки отчёты тестов выгружаются как артефакты.

Публикация в GitHub Packages (`https://maven.pkg.github.com/isToxic/t-bank-sdk`). Учётные данные читаются из свойств Gradle `gpr.user` / `gpr.token` либо из переменных окружения `GH_USERNAME` / `GH_TOKEN`:

    # вариант 1: свойства Gradle
    ./gradlew publish -Pgpr.user=<user> -Pgpr.token=<token>

    # вариант 2: переменные окружения
    GH_USERNAME=<user> GH_TOKEN=<token> ./gradlew publish

Версия определяется в порядке приоритета: переменная окружения `VERSION_TO_PUBLISH` → свойство `-Pversion` → `0.0.0-SNAPSHOT`. В CI ([`.github/workflows/gradle-publish.yml`](.github/workflows/gradle-publish.yml)) публикация запускается событием `release: published` (или вручную через `workflow_dispatch`), а версия берётся из тега релиза и передаётся через `VERSION_TO_PUBLISH`.

Локальный `gradle.properties` с `gpr.user` / `gpr.token` включён в `.gitignore` и не должен попадать в репозиторий.

## 📄 Лицензия

Apache License 2.0. См. файл [LICENSE](LICENSE).

## 👤 Автор

**Stepan Mokrov**  
GitHub: [@isToxic](https://github.com/isToxic)
Telegram: [@istoxic](https://t.me/istoxic)
