package ru.practicum.stats.collector.config;

import com.netflix.appinfo.ApplicationInfoManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.event.GrpcServerStartedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Публикует фактический gRPC-порт инстанса в метаданные Eureka.
 * <p>
 * gRPC-сервер стартует на порту, который выдаёт ОС ({@code grpc.server.port=0}), и этот порт
 * заранее неизвестен, поэтому его нельзя указать в конфигурации клиентов. Как только сервер
 * запущен, порт попадает в метаданные инстанса под ключами {@code gRPC.port} и {@code gRPC_port}:
 * их читает {@code DiscoveryClientNameResolver} gRPC-клиента, который резолвит
 * {@code discovery:///collector}. Обновлённые метаданные уходят в Eureka при ближайшей
 * перерегистрации инстанса ({@code eureka.client.instance-info-replication-interval-seconds}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GrpcPortMetadataPublisher implements ApplicationListener<GrpcServerStartedEvent> {

    private static final String GRPC_PORT_METADATA_KEY = "gRPC.port";
    private static final String LEGACY_GRPC_PORT_METADATA_KEY = "gRPC_port";

    private final ApplicationInfoManager applicationInfoManager;

    @Override
    public void onApplicationEvent(GrpcServerStartedEvent event) {
        String port = String.valueOf(event.getPort());
        applicationInfoManager.registerAppMetadata(Map.of(
                GRPC_PORT_METADATA_KEY, port,
                LEGACY_GRPC_PORT_METADATA_KEY, port));
        log.info("gRPC server is started on port {}, the port is published to the Eureka metadata", port);
    }
}