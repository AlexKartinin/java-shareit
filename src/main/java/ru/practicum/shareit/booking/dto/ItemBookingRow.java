package ru.practicum.shareit.booking.dto;

import java.time.LocalDateTime;

public interface ItemBookingRow {

    Long getItemId();

    Long getId();

    Long getBookerId();

    LocalDateTime getStartDate();

    LocalDateTime getEndDate();
}
