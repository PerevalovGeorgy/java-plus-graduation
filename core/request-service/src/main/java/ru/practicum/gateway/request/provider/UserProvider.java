package ru.practicum.gateway.request.provider;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.client.RemoteCalls;
import ru.practicum.gateway.client.UserClient;
import ru.practicum.gateway.user.dto.UserDto;

/**
 * Доступ к user-service для проверки существования пользователя.
 */
@Component
@RequiredArgsConstructor
public class UserProvider {
    private static final String SERVICE = "user-service";

    private final UserClient userClient;

    public UserDto getUser(Long userId) {
        return RemoteCalls.call(SERVICE, () -> userClient.getUser(userId));
    }
}
