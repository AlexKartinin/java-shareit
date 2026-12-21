package ru.practicum.shareit.item;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.shareit.booking.Booking;
import ru.practicum.shareit.booking.BookingMapper;
import ru.practicum.shareit.booking.BookingRepository;
import ru.practicum.shareit.booking.BookingStatus;
import ru.practicum.shareit.booking.dto.BookingShortDto;
import ru.practicum.shareit.exception.ConflictException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.exception.ValidationException;
import ru.practicum.shareit.item.dto.CommentCreateDto;
import ru.practicum.shareit.item.dto.CommentDto;
import ru.practicum.shareit.item.dto.ItemDetailsDto;
import ru.practicum.shareit.item.dto.ItemDto;
import ru.practicum.shareit.item.model.Comment;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemServiceImpl implements ItemService {

    private final ItemRepository itemRepository;

    private final UserRepository userRepository;

    private final BookingRepository bookingRepository;

    private final CommentRepository commentRepository;

    private final Clock clock;

    @Override
    @Transactional
    public ItemDto create(long userId, ItemDto itemDto) {
        User owner = getUserOrThrow(userId);
        Item item = ItemMapper.toItem(itemDto);
        item.setOwner(owner);
        return ItemMapper.toItemDto(itemRepository.save(item));
    }

    @Override
    @Transactional
    public ItemDto update(long userId, long itemId, ItemDto itemDto) {
        ensureUserExists(userId);
        Item item = getItemOrThrow(itemId);
        if (!item.getOwner().getId().equals(userId)) {
            throw new ConflictException("Редактировать вещь может только её владелец");
        }
        String newName = null;
        if (itemDto.getName() != null) {
            if (itemDto.getName().isBlank()) {
                throw new ValidationException("Название не может быть пустым");
            }
            newName = itemDto.getName().trim();
        }
        String newDescription = null;
        if (itemDto.getDescription() != null) {
            if (itemDto.getDescription().isBlank()) {
                throw new ValidationException("Описание не может быть пустым");
            }
            newDescription = itemDto.getDescription().trim();
        }
        if (newName != null) {
            item.setName(newName);
        }
        if (newDescription != null) {
            item.setDescription(newDescription);
        }
        if (itemDto.getAvailable() != null) {
            item.setAvailable(itemDto.getAvailable());
        }
        return ItemMapper.toItemDto(itemRepository.saveAndFlush(item));
    }

    @Override
    public ItemDetailsDto getById(long itemId, Long userId) {
        Item item = getItemOrThrow(itemId);
        List<CommentDto> comments = commentRepository.findAllByItemId(itemId).stream()
                .map(CommentMapper::toCommentDto)
                .toList();
        BookingShortDto lastBooking = null;
        BookingShortDto nextBooking = null;
        if (userId != null && userId.equals(item.getOwner().getId())) {
            LocalDateTime now = LocalDateTime.now(clock);
            lastBooking = bookingRepository.findLastBookingForItem(itemId, BookingStatus.APPROVED, now, Limit.of(1))
                    .stream()
                    .findFirst()
                    .map(BookingMapper::toShortDto)
                    .orElse(null);
            nextBooking = bookingRepository.findNextBookingForItem(itemId, BookingStatus.APPROVED, now, Limit.of(1))
                    .stream()
                    .findFirst()
                    .map(BookingMapper::toShortDto)
                    .orElse(null);
        }
        return ItemMapper.toItemDetailsDto(item, lastBooking, nextBooking, comments);
    }

    @Override
    public List<ItemDetailsDto> getByOwner(long userId) {
        ensureUserExists(userId);
        List<Item> items = itemRepository.findByOwnerIdOrderByIdAsc(userId);
        if (items.isEmpty()) {
            return List.of();
        }
        List<Long> itemIds = items.stream()
                .map(Item::getId)
                .toList();
        LocalDateTime now = LocalDateTime.now(clock);
        String approved = BookingStatus.APPROVED.name();
        Map<Long, BookingShortDto> lastBookings = toBookingMap(
                bookingRepository.findLastBookings(itemIds, approved, now)
        );
        Map<Long, BookingShortDto> nextBookings = toBookingMap(
                bookingRepository.findNextBookings(itemIds, approved, now)
        );
        Map<Long, List<CommentDto>> commentsByItem = new HashMap<>();
        for (Comment comment : commentRepository.findAllByItemIdIn(itemIds)) {
            commentsByItem
                    .computeIfAbsent(comment.getItem().getId(), ignored -> new ArrayList<>())
                    .add(CommentMapper.toCommentDto(comment));
        }
        return items.stream()
                .map(item -> ItemMapper.toItemDetailsDto(
                        item,
                        lastBookings.get(item.getId()),
                        nextBookings.get(item.getId()),
                        commentsByItem.getOrDefault(item.getId(), List.of())
                ))
                .toList();
    }

    @Override
    public List<ItemDto> search(String text) {
        if (text.isBlank()) {
            return List.of();
        }
        return itemRepository.searchAvailable(text.trim()).stream()
                .map(ItemMapper::toItemDto)
                .toList();
    }

    @Override
    @Transactional
    public CommentDto addComment(long userId, long itemId, CommentCreateDto commentDto) {
        User author = getUserOrThrow(userId);
        Item item = getItemOrThrow(itemId);
        LocalDateTime now = LocalDateTime.now(clock);
        boolean hasCompletedBooking = bookingRepository.existsByItemIdAndBookerIdAndStatusAndEndBefore(
                itemId, userId, BookingStatus.APPROVED, now
        );
        if (!hasCompletedBooking) {
            throw new ValidationException("Оставить отзыв может только арендатор после завершения бронирования");
        }
        Comment comment = CommentMapper.toComment(commentDto, item, author, now);
        return CommentMapper.toCommentDto(commentRepository.save(comment));
    }

    private Map<Long, BookingShortDto> toBookingMap(List<Booking> bookings) {
        Map<Long, BookingShortDto> result = new HashMap<>();
        for (Booking booking : bookings) {
            result.put(booking.getItem().getId(), BookingMapper.toShortDto(booking));
        }
        return result;
    }

    private void ensureUserExists(long userId) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }
    }

    private User getUserOrThrow(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
    }

    private Item getItemOrThrow(long itemId) {
        return itemRepository.findById(itemId)
                .orElseThrow(() -> new NotFoundException("Вещь с id=" + itemId + " не найдена"));
    }
}
