package ru.practicum.gateway.request.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Строка-замок события. Позволяет сериализовать операции, которые меняют число
 * подтверждённых заявок, и не превысить лимит участников при конкурентных запросах.
 */
@Entity
@Table(name = "event_participation_locks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EventParticipationLock {
    @Id
    @Column(name = "event_id", nullable = false)
    private Long eventId;
}
