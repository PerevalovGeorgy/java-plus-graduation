package ru.practicum.gateway.event.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.client.RemoteCalls;
import ru.practicum.gateway.client.UserClient;
import ru.practicum.gateway.user.dto.UserDto;
import ru.practicum.gateway.user.dto.UserShortDto;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Доступ к user-service. Одиночный запрос валидирует пользователя,
 * батч-запрос используется для обогащения событий без N+1.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserProvider {
    private static final String SERVICE = "user-service";

    private final UserClient userClient;

    public UserDto getUser(Long userId) {
        return RemoteCalls.call(SERVICE, () -> userClient.getUser(userId));
    }

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "emptyUsers")
    public Map<Long, UserShortDto> getUsers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return RemoteCalls.call(SERVICE, () -> userClient.getUsers(List.copyOf(userIds))).stream()
                .collect(Collectors.toMap(UserDto::getId, user -> new UserShortDto(user.getId(), user.getName())));
    }

    private Map<Long, UserShortDto> emptyUsers(Collection<Long> userIds, Throwable throwable) {
        log.warn("Unable to load users {}: {}", userIds, throwable.getMessage());
        return Map.of();
    }
}
