package ru.practicum.shareit.item.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.practicum.shareit.booking.dto.BookingShortDto;

import java.util.List;

@Getter
@AllArgsConstructor
public class ItemDetailsDto {

    private final Long id;

    private final String name;

    private final String description;

    private final Boolean available;

    private final Long requestId;

    @JsonInclude(JsonInclude.Include.ALWAYS)
    private final BookingShortDto lastBooking;

    @JsonInclude(JsonInclude.Include.ALWAYS)
    private final BookingShortDto nextBooking;

    private final List<CommentDto> comments;
}
