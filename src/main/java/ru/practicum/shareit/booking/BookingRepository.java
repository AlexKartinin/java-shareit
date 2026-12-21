package ru.practicum.shareit.booking;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("""
            select b from Booking b
            join fetch b.booker
            join fetch b.item
            where b.id = :id
            """)
    Optional<Booking> findDetailsById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where bk.id = :bookerId
            order by b.start desc, b.id desc
            """)
    List<Booking> findAllByBookerId(@Param("bookerId") Long bookerId);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where bk.id = :bookerId
              and b.start <= :now
              and b.end >= :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findCurrentByBookerId(@Param("bookerId") Long bookerId,
                                        @Param("now") LocalDateTime now);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where bk.id = :bookerId
              and b.end < :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findPastByBookerId(@Param("bookerId") Long bookerId,
                                     @Param("now") LocalDateTime now);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where bk.id = :bookerId
              and b.start > :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findFutureByBookerId(@Param("bookerId") Long bookerId,
                                       @Param("now") LocalDateTime now);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where bk.id = :bookerId
              and b.status = :status
            order by b.start desc, b.id desc
            """)
    List<Booking> findByBookerIdAndStatus(@Param("bookerId") Long bookerId,
                                          @Param("status") BookingStatus status);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where i.owner.id = :ownerId
            order by b.start desc, b.id desc
            """)
    List<Booking> findAllByOwnerId(@Param("ownerId") Long ownerId);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where i.owner.id = :ownerId
              and b.start <= :now
              and b.end >= :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findCurrentByOwnerId(@Param("ownerId") Long ownerId,
                                       @Param("now") LocalDateTime now);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where i.owner.id = :ownerId
              and b.end < :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findPastByOwnerId(@Param("ownerId") Long ownerId,
                                    @Param("now") LocalDateTime now);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where i.owner.id = :ownerId
              and b.start > :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findFutureByOwnerId(@Param("ownerId") Long ownerId,
                                      @Param("now") LocalDateTime now);

    @Query("""
            select b from Booking b
            join fetch b.booker bk
            join fetch b.item i
            where i.owner.id = :ownerId
              and b.status = :status
            order by b.start desc, b.id desc
            """)
    List<Booking> findByOwnerIdAndStatus(@Param("ownerId") Long ownerId,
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
            select b from Booking b
            where b.item.id = :itemId
              and b.status = :status
              and b.start <= :now
            order by b.start desc, b.id desc
            """)
    List<Booking> findLastBookingForItem(@Param("itemId") Long itemId,
                                         @Param("status") BookingStatus status,
                                         @Param("now") LocalDateTime now,
                                         Limit limit);

    @Query("""
            select b from Booking b
            where b.item.id = :itemId
              and b.status = :status
              and b.start > :now
            order by b.start asc, b.id asc
            """)
    List<Booking> findNextBookingForItem(@Param("itemId") Long itemId,
                                         @Param("status") BookingStatus status,
                                         @Param("now") LocalDateTime now,
                                         Limit limit);

    @Query(value = """
            select id, start_date, end_date, item_id, booker_id, status
            from (
                select b.id,
                       b.start_date,
                       b.end_date,
                       b.item_id,
                       b.booker_id,
                       b.status,
                       row_number() over (partition by b.item_id order by b.start_date desc, b.id desc) as rn
                from bookings b
                where b.item_id in (:itemIds)
                  and b.status = :status
                  and b.start_date <= :now
            ) ranked
            where ranked.rn = 1
            """, nativeQuery = true)
    List<Booking> findLastBookings(@Param("itemIds") Collection<Long> itemIds,
                                   @Param("status") String status,
                                   @Param("now") LocalDateTime now);

    @Query(value = """
            select id, start_date, end_date, item_id, booker_id, status
            from (
                select b.id,
                       b.start_date,
                       b.end_date,
                       b.item_id,
                       b.booker_id,
                       b.status,
                       row_number() over (partition by b.item_id order by b.start_date asc, b.id asc) as rn
                from bookings b
                where b.item_id in (:itemIds)
                  and b.status = :status
                  and b.start_date > :now
            ) ranked
            where ranked.rn = 1
            """, nativeQuery = true)
    List<Booking> findNextBookings(@Param("itemIds") Collection<Long> itemIds,
                                   @Param("status") String status,
                                   @Param("now") LocalDateTime now);
}
