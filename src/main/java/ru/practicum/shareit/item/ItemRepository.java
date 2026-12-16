package ru.practicum.shareit.item;

import ru.practicum.shareit.item.model.Item;

import java.util.List;
import java.util.Optional;

public interface ItemRepository {

    Item save(Item item);

    Optional<Item> findById(long id);

    List<Item> findByOwnerId(long ownerId);

    List<Item> findAll();

    void deleteByOwnerId(long ownerId);
}
