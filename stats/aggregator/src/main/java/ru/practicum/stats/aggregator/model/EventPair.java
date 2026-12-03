package ru.practicum.stats.aggregator.model;

/**
 * Упорядоченная пара идентификаторов событий: первым всегда хранится меньший идентификатор.
 * Используется как ключ накопленных сумм минимальных весов.
 */
public record EventPair(long first, long second) {

    public static EventPair of(long eventA, long eventB) {
        return eventA <= eventB ? new EventPair(eventA, eventB) : new EventPair(eventB, eventA);
    }
}
