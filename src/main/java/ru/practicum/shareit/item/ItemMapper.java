package ru.practicum.shareit.item;

import ru.practicum.shareit.item.dto.ItemDto;
import ru.practicum.shareit.item.model.Item;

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
