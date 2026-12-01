package ru.practicum.gateway.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Response;
import feign.codec.ErrorDecoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.exception.ApiError;
import ru.practicum.gateway.exception.BadRequestException;
import ru.practicum.gateway.exception.ConflictException;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.exception.ServiceUnavailableException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Преобразует ответы удалённых сервисов в доменные исключения,
 * чтобы клиент получал осмысленные 400/404/409 вместо FeignException.
 * Бин регистрируется в контексте приложения, поэтому Spring Cloud OpenFeign
 * использует его вместо стандартного {@code ErrorDecoder.Default}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ApiErrorDecoder implements ErrorDecoder {

    private final ObjectMapper objectMapper;

    @Override
    public Exception decode(String methodKey, Response response) {
        String message = extractMessage(response);
        return switch (response.status()) {
            case 400 -> new BadRequestException(message);
            case 404 -> new NotFoundException(message);
            case 409 -> new ConflictException(message);
            default -> {
                log.warn("Remote call {} failed with status {}", methodKey, response.status());
                yield new ServiceUnavailableException("Service is temporarily unavailable: " + methodKey);
            }
        };
    }

    private String extractMessage(Response response) {
        String body = readBody(response);
        if (body != null && !body.isBlank()) {
            try {
                ApiError apiError = objectMapper.readValue(body, ApiError.class);
                if (apiError.message() != null && !apiError.message().isBlank()) {
                    return apiError.message();
                }
            } catch (IOException exception) {
                log.debug("Unable to parse remote error body", exception);
            }
            return body;
        }
        return "Remote call failed with status " + response.status();
    }

    private String readBody(Response response) {
        if (response.body() == null) {
            return null;
        }
        try (InputStream stream = response.body().asInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            log.debug("Unable to read remote error body", exception);
            return null;
        }
    }
}
