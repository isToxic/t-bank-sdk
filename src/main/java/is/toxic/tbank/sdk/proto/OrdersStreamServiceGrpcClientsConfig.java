package is.toxic.tbank.sdk.proto;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.grpc.client.ImportGrpcClients;
import ru.tinkoff.piapi.contract.v1.OrdersStreamServiceGrpc;

/**
 * Автоконфигурация gRPC-клиентов сервиса {@code OrdersStreamService} — потоки статуса заявок
 * и сделок по счёту в реальном времени.
 *
 * <p>Регистрирует все стабы {@link OrdersStreamServiceGrpc} (асинхронный, блокирующий,
 * блокирующий V2 и future) как бины Spring на gRPC-канале с именем {@code t-bank}. Подписки на
 * потоки выполняются через асинхронный стаб и {@code StreamObserver}.
 *
 * <p>Адрес канала берётся из свойства {@code spring.grpc.client.channel.t-bank.target}. Если оно
 * не задано, SDK подставляет адрес, вычисленный по {@code platforms.t-bank.mode} или
 * {@code platforms.t-bank.url} (см.
 * {@link is.toxic.tbank.sdk.config.TinkoffGrpcChannelDefaultsPostProcessor}).
 *
 * <p>Автоконфигурация регистрируется через
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * и отключается свойством {@code spring.autoconfigure.exclude}.
 *
 * @see is.toxic.tbank.sdk.config.TinkoffProperties
 */
@AutoConfiguration
@ImportGrpcClients(
    target = "t-bank",
    types = {
        OrdersStreamServiceGrpc.OrdersStreamServiceStub.class,
        OrdersStreamServiceGrpc.OrdersStreamServiceBlockingV2Stub.class,
        OrdersStreamServiceGrpc.OrdersStreamServiceBlockingStub.class,
        OrdersStreamServiceGrpc.OrdersStreamServiceFutureStub.class
    }
)
public class OrdersStreamServiceGrpcClientsConfig {
}
