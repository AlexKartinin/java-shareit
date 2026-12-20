package ru.practicum.shareit.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.shareit.booking.dto.BookingApproveInfo;
import ru.practicum.shareit.booking.dto.BookingCreateDto;
import ru.practicum.shareit.booking.dto.BookingDetailsProjection;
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

    private static final long START_GRACE_SECONDS = 2L;

    private final BookingRepository bookingRepository;

    private final ItemRepository itemRepository;

    private final UserRepository userRepository;

    private final Clock clock;

    @Override
    @Transactional
    public BookingResponseDto create(long userId, BookingCreateDto bookingDto) {
        LocalDateTime start = bookingDto.getStart().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime end = bookingDto.getEnd().truncatedTo(ChronoUnit.SECONDS);
        validateBookingDates(start, end, LocalDateTime.now(clock));

        User booker = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
        Item item = itemRepository.findByIdForUpdate(bookingDto.getItemId())
                .orElseThrow(() -> new NotFoundException("Вещь с id=" + bookingDto.getItemId() + " не найдена"));
        validateBookingDates(start, end, LocalDateTime.now(clock));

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

        Booking booking = new Booking();
        booking.setStart(start);
        booking.setEnd(end);
        booking.setItem(item);
        booking.setBooker(booker);
        booking.setStatus(BookingStatus.WAITING);
        return BookingMapper.toResponseDto(bookingRepository.save(booking));
    }

    @Override
    @Transactional
    public BookingResponseDto approve(long userId, long bookingId, String approvedParam) {
        boolean approved = parseApproved(approvedParam);
        BookingApproveInfo info = bookingRepository.findApproveInfoById(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронирование с id=" + bookingId + " не найдено"));
        if (!info.getOwnerId().equals(userId)) {
            throw new ForbiddenException("Подтверждать или отклонять бронирование может только владелец вещи");
        }
        if (info.getStatus() != BookingStatus.WAITING) {
            throw new ValidationException("Статус бронирования уже изменён");
        }

        if (approved) {
            Item item = itemRepository.findByIdForUpdate(info.getItemId())
                    .orElseThrow(() -> new NotFoundException("Вещь с id=" + info.getItemId() + " не найдена"));
            Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                    .orElseThrow(() -> new NotFoundException("Бронирование с id=" + bookingId + " не найдено"));
            if (!item.getOwner().getId().equals(userId)) {
                throw new ForbiddenException("Подтверждать или отклонять бронирование может только владелец вещи");
            }
            if (booking.getStatus() != BookingStatus.WAITING) {
                throw new ValidationException("Статус бронирования уже изменён");
            }
            if (!booking.getEnd().isAfter(LocalDateTime.now(clock))) {
                throw new ValidationException("Нельзя подтвердить уже завершившееся бронирование");
            }
            boolean overlaps = bookingRepository.existsByItemIdAndStatusAndStartLessThanAndEndGreaterThan(
                    info.getItemId(), BookingStatus.APPROVED, booking.getEnd(), booking.getStart()
            );
            if (overlaps) {
                throw new ValidationException("Вещь уже забронирована на указанный период");
            }
            booking.setStatus(BookingStatus.APPROVED);
            return BookingMapper.toResponseDto(booking);
        }

        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронирование с id=" + bookingId + " не найдено"));
        if (booking.getStatus() != BookingStatus.WAITING) {
            throw new ValidationException("Статус бронирования уже изменён");
        }
        booking.setStatus(BookingStatus.REJECTED);
        return BookingMapper.toResponseDto(booking);
    }

    @Override
    public BookingResponseDto getById(long userId, long bookingId) {
        BookingDetailsProjection booking = bookingRepository.findDetailsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронирование с id=" + bookingId + " не найдено"));
        boolean isBooker = booking.getBookerId().equals(userId);
        boolean isOwner = booking.getOwnerId().equals(userId);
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
        return switch (state) {
            case ALL -> bookingRepository.findAllDtosByBookerId(userId);
            case CURRENT -> bookingRepository.findCurrentDtosByBookerId(userId, now);
            case PAST -> bookingRepository.findPastDtosByBookerId(userId, now);
            case FUTURE -> bookingRepository.findFutureDtosByBookerId(userId, now);
            case WAITING -> bookingRepository.findStatusDtosByBookerId(userId, BookingStatus.WAITING);
            case REJECTED -> bookingRepository.findStatusDtosByBookerId(userId, BookingStatus.REJECTED);
        };
    }

    @Override
    public List<BookingResponseDto> getByOwner(long userId, String stateParam) {
        BookingState state = parseState(stateParam);
        ensureUserExists(userId);
        LocalDateTime now = LocalDateTime.now(clock);
        return switch (state) {
            case ALL -> bookingRepository.findAllDtosByOwnerId(userId);
            case CURRENT -> bookingRepository.findCurrentDtosByOwnerId(userId, now);
            case PAST -> bookingRepository.findPastDtosByOwnerId(userId, now);
            case FUTURE -> bookingRepository.findFutureDtosByOwnerId(userId, now);
            case WAITING -> bookingRepository.findStatusDtosByOwnerId(userId, BookingStatus.WAITING);
            case REJECTED -> bookingRepository.findStatusDtosByOwnerId(userId, BookingStatus.REJECTED);
        };
    }

    private void validateBookingDates(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        if (!end.isAfter(start)) {
            throw new ValidationException("Дата окончания бронирования должна быть позже даты начала");
        }
        if (!end.isAfter(now)) {
            throw new ValidationException("Дата окончания бронирования не может быть в прошлом");
        }
        if (start.isBefore(now.minusSeconds(START_GRACE_SECONDS))) {
            throw new ValidationException("Дата начала бронирования не может быть в прошлом");
        }
    }

    private boolean parseApproved(String approvedParam) {
        if ("true".equals(approvedParam)) {
            return true;
        }
        if ("false".equals(approvedParam)) {
            return false;
        }
        throw new ValidationException("Параметр approved должен быть true или false");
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
