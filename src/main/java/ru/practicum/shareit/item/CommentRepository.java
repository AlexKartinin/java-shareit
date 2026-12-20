package ru.practicum.shareit.item;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.shareit.item.dto.CommentDto;
import ru.practicum.shareit.item.dto.ItemCommentProjection;
import ru.practicum.shareit.item.model.Comment;

import java.util.Collection;
import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    @Query("""
            select new ru.practicum.shareit.item.dto.CommentDto(c.id, c.text, c.author.name, c.created)
            from Comment c
            where c.item.id = :itemId
            order by c.created desc, c.id desc
            """)
    List<CommentDto> findDtosByItemId(@Param("itemId") Long itemId);

    @Query("""
            select new ru.practicum.shareit.item.dto.ItemCommentProjection(
                c.item.id, c.id, c.text, c.author.name, c.created
            )
            from Comment c
            where c.item.id in :itemIds
            order by c.created desc, c.id desc
            """)
    List<ItemCommentProjection> findDtosByItemIdIn(@Param("itemIds") Collection<Long> itemIds);
}
