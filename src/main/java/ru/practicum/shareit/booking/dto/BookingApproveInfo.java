package ru.practicum.shareit.booking.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.practicum.shareit.booking.BookingStatus;

@Getter
@AllArgsConstructor
public class BookingApproveInfo {

    private final Long itemId;

    private final Long ownerId;

    private final BookingStatus status;
}
