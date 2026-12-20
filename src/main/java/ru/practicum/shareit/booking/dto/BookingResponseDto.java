package ru.practicum.shareit.booking.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.practicum.shareit.booking.BookingStatus;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class BookingResponseDto {

    private final Long id;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private final LocalDateTime start;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private final LocalDateTime end;

    private final BookingStatus status;

    private final BookerDto booker;

    private final ItemShortDto item;

    public BookingResponseDto(Long id,
                              LocalDateTime start,
                              LocalDateTime end,
                              BookingStatus status,
                              Long bookerId,
                              String bookerName,
                              Long itemId,
                              String itemName) {
        this(id, start, end, status, new BookerDto(bookerId, bookerName), new ItemShortDto(itemId, itemName));
    }

    @Getter
    @AllArgsConstructor
    public static class BookerDto {

        private final Long id;

        private final String name;
    }

    @Getter
    @AllArgsConstructor
    public static class ItemShortDto {

        private final Long id;

        private final String name;
    }
}
