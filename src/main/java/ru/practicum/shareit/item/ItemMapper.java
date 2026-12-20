package ru.practicum.shareit.item;

import ru.practicum.shareit.booking.dto.BookingShortDto;
import ru.practicum.shareit.item.dto.CommentDto;
import ru.practicum.shareit.item.dto.ItemCommentProjection;
import ru.practicum.shareit.item.dto.ItemDetailsDto;
import ru.practicum.shareit.item.dto.ItemDto;
import ru.practicum.shareit.item.model.Item;

import java.util.List;

public final class ItemMapper {

    private ItemMapper() {
    }

    public static ItemDto toItemDto(Item item) {
        Long requestId = item.getRequest() == null ? null : item.getRequest().getId();
        return new ItemDto(
                item.getId(),
                item.getName(),
                item.getDescription(),
                item.getAvailable(),
                requestId
        );
    }

    public static ItemDetailsDto toItemDetailsDto(Item item,
                                                  BookingShortDto lastBooking,
                                                  BookingShortDto nextBooking,
                                                  List<CommentDto> comments) {
        Long requestId = item.getRequest() == null ? null : item.getRequest().getId();
        return new ItemDetailsDto(
                item.getId(),
                item.getName(),
                item.getDescription(),
                item.getAvailable(),
                requestId,
                lastBooking,
                nextBooking,
                comments
        );
    }

    public static CommentDto toCommentDto(ItemCommentProjection projection) {
        return new CommentDto(
                projection.getId(),
                projection.getText(),
                projection.getAuthorName(),
                projection.getCreated()
        );
    }

    public static Item toItem(ItemDto itemDto) {
        Item item = new Item();
        item.setName(trim(itemDto.getName()));
        item.setDescription(trim(itemDto.getDescription()));
        item.setAvailable(itemDto.getAvailable());
        return item;
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
