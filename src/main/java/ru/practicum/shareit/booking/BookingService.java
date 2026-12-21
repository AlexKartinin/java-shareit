package ru.practicum.shareit.booking;

import ru.practicum.shareit.booking.dto.BookingCreateDto;
import ru.practicum.shareit.booking.dto.BookingResponseDto;

import java.util.List;

public interface BookingService {

    BookingResponseDto create(long userId, BookingCreateDto bookingDto);

    BookingResponseDto approve(long userId, long bookingId, boolean approved);

    BookingResponseDto getById(long userId, long bookingId);

    List<BookingResponseDto> getByBooker(long userId, String state);

    List<BookingResponseDto> getByOwner(long userId, String state);
}
