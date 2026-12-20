package ru.practicum.shareit.booking;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.shareit.booking.dto.BookingApproveInfo;
import ru.practicum.shareit.booking.dto.BookingDetailsProjection;
import ru.practicum.shareit.booking.dto.BookingResponseDto;
import ru.practicum.shareit.booking.dto.BookingShortDto;
import ru.practicum.shareit.booking.dto.ItemBookingRow;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingDetailsProjection(
                b.id, b.start, b.end, b.status,
                bk.id, bk.name, i.id, i.name, i.owner.id
            )
            from Booking b
            join b.booker bk
            join b.item i
            where b.id = :id
            """)
    Optional<BookingDetailsProjection> findDetailsById(@Param("id") Long id);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingApproveInfo(i.id, i.owner.id, b.status)
            from Booking b
            join b.item i
            where b.id = :id
            """)
    Optional<BookingApproveInfo> findApproveInfoById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where bk.id = :bookerId
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findAllDtosByBookerId(@Param("bookerId") Long bookerId);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where bk.id = :bookerId
              and b.start <= :now
              and b.end >= :now
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findCurrentDtosByBookerId(@Param("bookerId") Long bookerId,
                                                       @Param("now") LocalDateTime now);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where bk.id = :bookerId
              and b.end < :now
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findPastDtosByBookerId(@Param("bookerId") Long bookerId,
                                                    @Param("now") LocalDateTime now);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where bk.id = :bookerId
              and b.start > :now
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findFutureDtosByBookerId(@Param("bookerId") Long bookerId,
                                                      @Param("now") LocalDateTime now);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where bk.id = :bookerId
              and b.status = :status
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findStatusDtosByBookerId(@Param("bookerId") Long bookerId,
                                                      @Param("status") BookingStatus status);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where i.owner.id = :ownerId
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findAllDtosByOwnerId(@Param("ownerId") Long ownerId);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where i.owner.id = :ownerId
              and b.start <= :now
              and b.end >= :now
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findCurrentDtosByOwnerId(@Param("ownerId") Long ownerId,
                                                      @Param("now") LocalDateTime now);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where i.owner.id = :ownerId
              and b.end < :now
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findPastDtosByOwnerId(@Param("ownerId") Long ownerId,
                                                   @Param("now") LocalDateTime now);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where i.owner.id = :ownerId
              and b.start > :now
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findFutureDtosByOwnerId(@Param("ownerId") Long ownerId,
                                                     @Param("now") LocalDateTime now);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingResponseDto(
                b.id, b.start, b.end, b.status, bk.id, bk.name, i.id, i.name
            )
            from Booking b
            join b.booker bk
            join b.item i
            where i.owner.id = :ownerId
              and b.status = :status
            order by b.start desc, b.id desc
            """)
    List<BookingResponseDto> findStatusDtosByOwnerId(@Param("ownerId") Long ownerId,
                                                     @Param("status") BookingStatus status);

    boolean existsByItemIdAndStatusAndStartLessThanAndEndGreaterThan(Long itemId,
                                                                     BookingStatus status,
                                                                     LocalDateTime end,
                                                                     LocalDateTime start);

    boolean existsByItemIdAndBookerIdAndStatusAndEndBefore(Long itemId,
                                                           Long bookerId,
                                                           BookingStatus status,
                                                           LocalDateTime time);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingShortDto(b.id, b.booker.id, b.start, b.end)
            from Booking b
            where b.item.id = :itemId
              and b.status = :status
              and b.start <= :now
            order by b.start desc, b.id desc
            """)
    List<BookingShortDto> findLastBookingForItem(@Param("itemId") Long itemId,
                                                 @Param("status") BookingStatus status,
                                                 @Param("now") LocalDateTime now,
                                                 Limit limit);

    @Query("""
            select new ru.practicum.shareit.booking.dto.BookingShortDto(b.id, b.booker.id, b.start, b.end)
            from Booking b
            where b.item.id = :itemId
              and b.status = :status
              and b.start > :now
            order by b.start asc, b.id asc
            """)
    List<BookingShortDto> findNextBookingForItem(@Param("itemId") Long itemId,
                                                 @Param("status") BookingStatus status,
                                                 @Param("now") LocalDateTime now,
                                                 Limit limit);

    @Query(value = """
            select item_id as itemId,
                   id as id,
                   booker_id as bookerId,
                   start_date as startDate,
                   end_date as endDate
            from (
                select b.item_id,
                       b.id,
                       b.booker_id,
                       b.start_date,
                       b.end_date,
                       row_number() over (partition by b.item_id order by b.start_date desc, b.id desc) as rn
                from bookings b
                where b.item_id in (:itemIds)
                  and b.status = :status
                  and b.start_date <= :now
            ) ranked
            where ranked.rn = 1
            """, nativeQuery = true)
    List<ItemBookingRow> findLastBookings(@Param("itemIds") Collection<Long> itemIds,
                                          @Param("status") String status,
                                          @Param("now") LocalDateTime now);

    @Query(value = """
            select item_id as itemId,
                   id as id,
                   booker_id as bookerId,
                   start_date as startDate,
                   end_date as endDate
            from (
                select b.item_id,
                       b.id,
                       b.booker_id,
                       b.start_date,
                       b.end_date,
                       row_number() over (partition by b.item_id order by b.start_date asc, b.id asc) as rn
                from bookings b
                where b.item_id in (:itemIds)
                  and b.status = :status
                  and b.start_date > :now
            ) ranked
            where ranked.rn = 1
            """, nativeQuery = true)
    List<ItemBookingRow> findNextBookings(@Param("itemIds") Collection<Long> itemIds,
                                          @Param("status") String status,
                                          @Param("now") LocalDateTime now);
}
