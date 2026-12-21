package ru.practicum.shareit.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.shareit.booking.dto.BookingCreateDto;
import ru.practicum.shareit.booking.dto.BookingResponseDto;
import ru.practicum.shareit.exception.ForbiddenException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.exception.ValidationException;
import ru.practicum.shareit.item.ItemRepository;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingServiceImpl implements BookingService {

    private final BookingRepository bookingRepository;

    private final ItemRepository itemRepository;

    private final UserRepository userRepository;

    private final Clock clock;

    @Override
    @Transactional
    public BookingResponseDto create(long userId, BookingCreateDto bookingDto) {
        LocalDateTime start = bookingDto.getStart().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime end = bookingDto.getEnd().truncatedTo(ChronoUnit.SECONDS);
        validateBookingDates(start, end);

        User booker = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
        Item item = itemRepository.findByIdForUpdate(bookingDto.getItemId())
                .orElseThrow(() -> new NotFoundException("Вещь с id=" + bookingDto.getItemId() + " не найдена"));

        if (item.getOwner().getId().equals(userId)) {
            throw new NotFoundException("Владелец не может бронировать собственную вещь");
        }
        if (!Boolean.TRUE.equals(item.getAvailable())) {
            throw new ValidationException("Вещь недоступна для бронирования");
        }
        boolean overlaps = bookingRepository.existsByItemIdAndStatusAndStartLessThanAndEndGreaterThan(
                item.getId(), BookingStatus.APPROVED, end, start
        );
        if (overlaps) {
            throw new ValidationException("Вещь уже забронирована на указанный период");
        }

        Booking booking = BookingMapper.toBooking(bookingDto, item, booker);
        return BookingMapper.toResponseDto(bookingRepository.save(booking));
    }

    @Override
    @Transactional
    public BookingResponseDto approve(long userId, long bookingId, boolean approved) {
        if (!userRepository.existsById(userId)) {
            throw new ForbiddenException("Подтверждать или отклонять бронирование может только владелец вещи");
        }
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронирование с id=" + bookingId + " не найдено"));
        Item item = booking.getItem();
        if (!item.getOwner().getId().equals(userId)) {
            throw new ForbiddenException("Подтверждать или отклонять бронирование может только владелец вещи");
        }
        if (booking.getStatus() != BookingStatus.WAITING) {
            throw new ValidationException("Статус бронирования уже изменён");
        }

        if (approved) {
            itemRepository.findByIdForUpdate(item.getId())
                    .orElseThrow(() -> new NotFoundException("Вещь с id=" + item.getId() + " не найдена"));
            if (!booking.getEnd().isAfter(LocalDateTime.now(clock))) {
                throw new ValidationException("Нельзя подтвердить уже завершившееся бронирование");
            }
            boolean overlaps = bookingRepository.existsByItemIdAndStatusAndStartLessThanAndEndGreaterThan(
                    item.getId(), BookingStatus.APPROVED, booking.getEnd(), booking.getStart()
            );
            if (overlaps) {
                throw new ValidationException("Вещь уже забронирована на указанный период");
            }
            booking.setStatus(BookingStatus.APPROVED);
        } else {
            booking.setStatus(BookingStatus.REJECTED);
        }
        return BookingMapper.toResponseDto(booking);
    }

    @Override
    public BookingResponseDto getById(long userId, long bookingId) {
        Booking booking = bookingRepository.findDetailsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронирование с id=" + bookingId + " не найдено"));
        boolean isBooker = booking.getBooker().getId().equals(userId);
        boolean isOwner = booking.getItem().getOwner().getId().equals(userId);
        if (!isBooker && !isOwner) {
            throw new ForbiddenException("Просматривать бронирование может только автор или владелец вещи");
        }
        return BookingMapper.toResponseDto(booking);
    }

    @Override
    public List<BookingResponseDto> getByBooker(long userId, String stateParam) {
        BookingState state = parseState(stateParam);
        ensureUserExists(userId);
        LocalDateTime now = LocalDateTime.now(clock);
        List<Booking> bookings = switch (state) {
            case ALL -> bookingRepository.findAllByBookerId(userId);
            case CURRENT -> bookingRepository.findCurrentByBookerId(userId, now);
            case PAST -> bookingRepository.findPastByBookerId(userId, now);
            case FUTURE -> bookingRepository.findFutureByBookerId(userId, now);
            case WAITING -> bookingRepository.findByBookerIdAndStatus(userId, BookingStatus.WAITING);
            case REJECTED -> bookingRepository.findByBookerIdAndStatus(userId, BookingStatus.REJECTED);
        };
        return bookings.stream()
                .map(BookingMapper::toResponseDto)
                .toList();
    }

    @Override
    public List<BookingResponseDto> getByOwner(long userId, String stateParam) {
        BookingState state = parseState(stateParam);
        ensureUserExists(userId);
        LocalDateTime now = LocalDateTime.now(clock);
        List<Booking> bookings = switch (state) {
            case ALL -> bookingRepository.findAllByOwnerId(userId);
            case CURRENT -> bookingRepository.findCurrentByOwnerId(userId, now);
            case PAST -> bookingRepository.findPastByOwnerId(userId, now);
            case FUTURE -> bookingRepository.findFutureByOwnerId(userId, now);
            case WAITING -> bookingRepository.findByOwnerIdAndStatus(userId, BookingStatus.WAITING);
            case REJECTED -> bookingRepository.findByOwnerIdAndStatus(userId, BookingStatus.REJECTED);
        };
        return bookings.stream()
                .map(BookingMapper::toResponseDto)
                .toList();
    }

    private void validateBookingDates(LocalDateTime start, LocalDateTime end) {
        if (!end.isAfter(start)) {
            throw new ValidationException("Дата окончания бронирования должна быть позже даты начала");
        }
    }

    private BookingState parseState(String stateParam) {
        try {
            return BookingState.valueOf(stateParam.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ValidationException("Unknown state: " + stateParam);
        }
    }

    private void ensureUserExists(long userId) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }
    }
}
