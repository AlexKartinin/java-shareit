package ru.practicum.shareit.booking;

import ru.practicum.shareit.booking.dto.BookingDetailsProjection;
import ru.practicum.shareit.booking.dto.BookingResponseDto;
import ru.practicum.shareit.booking.dto.BookingShortDto;
import ru.practicum.shareit.booking.dto.ItemBookingRow;

public final class BookingMapper {

    private BookingMapper() {
    }

    public static BookingResponseDto toResponseDto(Booking booking) {
        return new BookingResponseDto(
                booking.getId(),
                booking.getStart(),
                booking.getEnd(),
                booking.getStatus(),
                booking.getBooker().getId(),
                booking.getBooker().getName(),
                booking.getItem().getId(),
                booking.getItem().getName()
        );
    }

    public static BookingResponseDto toResponseDto(BookingDetailsProjection projection) {
        return new BookingResponseDto(
                projection.getId(),
                projection.getStart(),
                projection.getEnd(),
                projection.getStatus(),
                projection.getBookerId(),
                projection.getBookerName(),
                projection.getItemId(),
                projection.getItemName()
        );
    }

    public static BookingShortDto toShortDto(ItemBookingRow row) {
        return new BookingShortDto(
                row.getId(),
                row.getBookerId(),
                row.getStartDate(),
                row.getEndDate()
        );
    }
}
