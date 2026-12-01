package ru.practicum.gateway.request.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.gateway.request.model.EventParticipationLock;

import java.util.Optional;

/**
 * Блокировки по событию. Запись создаётся один раз и далее используется
 * как точка сериализации для {@code SELECT ... FOR UPDATE}.
 */
public interface EventParticipationLockRepository extends JpaRepository<EventParticipationLock, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO event_participation_locks (event_id)
            VALUES (:eventId)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    void createIfAbsent(@Param("eventId") Long eventId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM EventParticipationLock l WHERE l.eventId = :eventId")
    Optional<EventParticipationLock> findForUpdate(@Param("eventId") Long eventId);
}
