package ru.practicum.gateway.client;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.practicum.gateway.exception.ServiceUnavailableException;

import java.util.function.Supplier;

/**
 * Обёртка для синхронных вызовов между сервисами. Ответы удалённого сервиса (400/404/409 и 5xx)
 * преобразует {@link ApiErrorDecoder}, поэтому здесь обрабатываются только транспортные сбои
 * Feign (нет соединения, таймаут) — они превращаются в 503.
 */
public final class RemoteCalls {
    private static final Logger LOG = LoggerFactory.getLogger(RemoteCalls.class);

    private RemoteCalls() {
    }

    public static <T> T call(String serviceName, Supplier<T> call) {
        try {
            return call.get();
        } catch (FeignException exception) {
            throw unavailable(serviceName, exception);
        }
    }

    public static void run(String serviceName, Runnable call) {
        try {
            call.run();
        } catch (FeignException exception) {
            throw unavailable(serviceName, exception);
        }
    }

    private static ServiceUnavailableException unavailable(String serviceName, FeignException exception) {
        LOG.debug("Transport failure calling {}: {}", serviceName, exception.getMessage(), exception);
        return new ServiceUnavailableException(
                "Service " + serviceName + " is temporarily unavailable", exception);
    }
}
