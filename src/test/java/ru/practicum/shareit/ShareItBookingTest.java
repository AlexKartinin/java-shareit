package ru.practicum.shareit;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import ru.practicum.shareit.exception.ErrorHandler;
import ru.practicum.shareit.item.ItemRepository;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserMapper;
import ru.practicum.shareit.user.UserRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:shareit_booking;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class ShareItBookingTest {

    private static final String USER_HEADER = "X-Sharer-User-Id";
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final Instant BASE_INSTANT = Instant.parse("2026-12-20T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private ErrorHandler errorHandler;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetClock() {
        clock.setInstant(BASE_INSTANT);
    }

    @Test
    void createApproveGetBookingAndValidateRules() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerId = createUser("Booker", email());
        int strangerId = createUser("Stranger", email());
        int itemId = createItem(ownerId, "Дрель", "Мощная", true);
        int unavailableItemId = createItem(ownerId, "Пила", "На ремонте", false);

        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);
        String start = FORMATTER.format(now.plusSeconds(1));
        String end = FORMATTER.format(now.plusHours(2));

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, ownerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, start, end)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, 999999)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, start, end)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(999999, start, end)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(unavailableItemId, start, end)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, end, end)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, end, start)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, FORMATTER.format(now.minusSeconds(1)), FORMATTER.format(now))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, FORMATTER.format(now.minusSeconds(3)), end)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":" + itemId + ",\"start\":\"bad-time\",\"end\":\"" + end + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(not(containsString("LocalDateTime"))));

        mockMvc.perform(put("/bookings/1"))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain"))
                .andExpect(status().isUnsupportedMediaType());

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":" + itemId
                                + ",\"start\":\"2026-12-20T14:00:00.0000001\""
                                + ",\"end\":\"2026-12-20T14:00:00.0000002\"}"))
                .andExpect(status().isBadRequest());

        int bookingId = createBooking(bookerId, itemId, start, end);

        mockMvc.perform(get("/bookings/" + bookingId).header(USER_HEADER, bookerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.start").value(start))
                .andExpect(jsonPath("$.end").value(end))
                .andExpect(jsonPath("$.booker.id").value(bookerId))
                .andExpect(jsonPath("$.booker.name").value("Booker"))
                .andExpect(jsonPath("$.item.id").value(itemId))
                .andExpect(jsonPath("$.item.name").value("Дрель"));

        mockMvc.perform(get("/bookings/" + bookingId).header(USER_HEADER, ownerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId));

        mockMvc.perform(get("/bookings/" + bookingId).header(USER_HEADER, strangerId))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, ownerId))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, ownerId).param("approved", "invalid"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, ownerId).param("approved", "maybe"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, strangerId).param("approved", "true"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, 999999).param("approved", "true"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, ownerId).param("approved", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(patch("/bookings/" + bookingId).header(USER_HEADER, ownerId).param("approved", "false"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/items/" + itemId).header(USER_HEADER, ownerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, strangerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId,
                                FORMATTER.format(now.plusMinutes(30)),
                                FORMATTER.format(now.plusHours(3)))))
                .andExpect(status().isBadRequest());

        createBooking(strangerId, itemId, end, FORMATTER.format(now.plusHours(4)));
    }

    @Test
    void expiredWaitingBookingCannotBeApprovedButCanBeRejected() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerId = createUser("Booker", email());
        int itemId = createItem(ownerId, "Фен", "Строительный", true);

        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);
        int bookingId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusSeconds(10)), FORMATTER.format(now.plusSeconds(20)));

        clock.setInstant(BASE_INSTANT.plusSeconds(30));

        mockMvc.perform(patch("/bookings/" + bookingId)
                        .header(USER_HEADER, ownerId)
                        .param("approved", "true"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/bookings/" + bookingId)
                        .header(USER_HEADER, ownerId)
                        .param("approved", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void overlappingWaitingBookingsAllowOnlyOneApproval() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerOne = createUser("One", email());
        int bookerTwo = createUser("Two", email());
        int itemId = createItem(ownerId, "Камера", "4K", true);

        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);
        int firstBookingId = createBooking(bookerOne, itemId,
                FORMATTER.format(now.plusHours(1)), FORMATTER.format(now.plusHours(3)));
        int secondBookingId = createBooking(bookerTwo, itemId,
                FORMATTER.format(now.plusHours(2)), FORMATTER.format(now.plusHours(4)));

        mockMvc.perform(patch("/bookings/" + firstBookingId)
                        .header(USER_HEADER, ownerId)
                        .param("approved", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(patch("/bookings/" + secondBookingId)
                        .header(USER_HEADER, ownerId)
                        .param("approved", "true"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/bookings/" + secondBookingId)
                        .header(USER_HEADER, ownerId)
                        .param("approved", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void listBookingsSupportsAllStatesForBookerAndOwnerAndSecondarySorting() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerId = createUser("Booker", email());
        int emptyUserId = createUser("Empty", email());
        int itemId = createItem(ownerId, "Байк", "Горный", true);

        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);

        int pastId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusSeconds(10)), FORMATTER.format(now.plusSeconds(20)));
        approve(ownerId, pastId, true);

        int currentId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusMinutes(5)), FORMATTER.format(now.plusHours(2)));
        approve(ownerId, currentId, true);

        int waitingFutureId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusHours(3)), FORMATTER.format(now.plusHours(4)));

        int rejectedFutureId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusHours(3)), FORMATTER.format(now.plusHours(5)));
        approve(ownerId, rejectedFutureId, false);

        clock.setInstant(BASE_INSTANT.plusSeconds(3600));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value(rejectedFutureId))
                .andExpect(jsonPath("$[1].id").value(waitingFutureId))
                .andExpect(jsonPath("$[2].id").value(currentId))
                .andExpect(jsonPath("$[3].id").value(pastId));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId).param("state", "current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(currentId));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId).param("state", "PAST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(pastId));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId).param("state", "FUTURE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(rejectedFutureId))
                .andExpect(jsonPath("$[1].id").value(waitingFutureId));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId).param("state", "WAITING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(waitingFutureId));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId).param("state", "REJECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(rejectedFutureId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, ownerId).param("state", "ALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value(rejectedFutureId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, ownerId).param("state", "CURRENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(currentId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, ownerId).param("state", "PAST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(pastId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, ownerId).param("state", "FUTURE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(rejectedFutureId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, ownerId).param("state", "WAITING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(waitingFutureId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, ownerId).param("state", "REJECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(rejectedFutureId));

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, emptyUserId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/bookings").header(USER_HEADER, bookerId).param("state", "UNSUPPORTED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Unknown state: UNSUPPORTED"));

        mockMvc.perform(get("/bookings").header(USER_HEADER, 999999))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/bookings/owner").header(USER_HEADER, 999999))
                .andExpect(status().isNotFound());
    }

    @Test
    void lastNextBookingsIgnoreCanceledCommentsRequireCompletedApprovedAndCascadeDelete() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerId = createUser("Booker", email());
        int strangerId = createUser("Stranger", email());
        int itemId = createItem(ownerId, "Проектор", "Full HD", true);

        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);

        int pastBookingId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusSeconds(10)), FORMATTER.format(now.plusSeconds(20)));
        approve(ownerId, pastBookingId, true);

        jdbcTemplate.update(
                "INSERT INTO bookings (start_date, end_date, item_id, booker_id, status) VALUES (?, ?, ?, ?, 'CANCELED')",
                now.plusSeconds(25), now.plusSeconds(35), itemId, strangerId
        );

        int rejectedPastId = createBooking(strangerId, itemId,
                FORMATTER.format(now.plusSeconds(30)), FORMATTER.format(now.plusSeconds(40)));
        approve(ownerId, rejectedPastId, false);

        int waitingPastId = createBooking(strangerId, itemId,
                FORMATTER.format(now.plusSeconds(40)), FORMATTER.format(now.plusSeconds(50)));

        int futureBookingId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusHours(2)), FORMATTER.format(now.plusHours(3)));
        approve(ownerId, futureBookingId, true);

        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Рано\"}"))
                .andExpect(status().isBadRequest());

        clock.setInstant(BASE_INSTANT.plusSeconds(15));
        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Ещё идёт\"}"))
                .andExpect(status().isBadRequest());

        clock.setInstant(BASE_INSTANT.plusSeconds(60));

        assertTrue(waitingPastId > 0);
        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, strangerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Только REJECTED и WAITING\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"" + "z".repeat(2049) + "\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, 999999)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Нет юзера\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/items/999999/comment")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Нет вещи\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/items/" + itemId + "/comment")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Отличный проектор\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.text").value("Отличный проектор"))
                .andExpect(jsonPath("$.authorName").value("Booker"))
                .andExpect(jsonPath("$.created").value(FORMATTER.format(now.plusSeconds(60))));

        mockMvc.perform(get("/items/" + itemId).header(USER_HEADER, ownerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastBooking.id").value(pastBookingId))
                .andExpect(jsonPath("$.lastBooking.bookerId").value(bookerId))
                .andExpect(jsonPath("$.nextBooking.id").value(futureBookingId))
                .andExpect(jsonPath("$.nextBooking.bookerId").value(bookerId))
                .andExpect(jsonPath("$.comments.length()").value(1))
                .andExpect(jsonPath("$.comments[0].authorName").value("Booker"));

        mockMvc.perform(get("/items/" + itemId).header(USER_HEADER, strangerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasKey("lastBooking")))
                .andExpect(jsonPath("$.lastBooking").value(nullValue()))
                .andExpect(jsonPath("$", hasKey("nextBooking")))
                .andExpect(jsonPath("$.nextBooking").value(nullValue()))
                .andExpect(jsonPath("$.comments.length()").value(1));

        mockMvc.perform(get("/items/" + itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasKey("lastBooking")))
                .andExpect(jsonPath("$.lastBooking").value(nullValue()))
                .andExpect(jsonPath("$", hasKey("nextBooking")))
                .andExpect(jsonPath("$.nextBooking").value(nullValue()))
                .andExpect(jsonPath("$.comments.length()").value(1));

        mockMvc.perform(delete("/users/" + bookerId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/items/" + itemId).header(USER_HEADER, ownerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastBooking").value(nullValue()))
                .andExpect(jsonPath("$.nextBooking").value(nullValue()))
                .andExpect(jsonPath("$.comments.length()").value(0));
    }

    @Test
    void ownerItemsListingWithDifferentCommentAuthorsUsesConstantQueryCount() throws Exception {
        int ownerId = createUser("Owner", email());
        int authorOne = createUser("AuthorOne", email());
        int authorTwo = createUser("AuthorTwo", email());
        int authorThree = createUser("AuthorThree", email());
        List<Integer> authors = List.of(authorOne, authorTwo, authorThree);
        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);

        for (int i = 0; i < 5; i++) {
            int itemId = createItem(ownerId, "Вещь " + i, "Описание " + i, true);
            int authorId = authors.get(i % authors.size());
            int pastId = createBooking(authorId, itemId,
                    FORMATTER.format(now.plusSeconds(10)), FORMATTER.format(now.plusSeconds(20)));
            approve(ownerId, pastId, true);
            int futureId = createBooking(authorId, itemId,
                    FORMATTER.format(now.plusHours(2)), FORMATTER.format(now.plusHours(3)));
            approve(ownerId, futureId, true);

            clock.setInstant(BASE_INSTANT.plusSeconds(60));
            mockMvc.perform(post("/items/" + itemId + "/comment")
                            .header(USER_HEADER, authorId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"text\":\"Отзыв " + i + "\"}"))
                    .andExpect(status().isOk());
            clock.setInstant(BASE_INSTANT);
        }

        clock.setInstant(BASE_INSTANT.plusSeconds(60));
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/items").header(USER_HEADER, ownerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].lastBooking.bookerId").value(authorOne))
                .andExpect(jsonPath("$[0].comments[0].authorName").value("AuthorOne"))
                .andExpect(jsonPath("$[1].comments[0].authorName").value("AuthorTwo"))
                .andExpect(jsonPath("$[2].comments[0].authorName").value("AuthorThree"))
                .andExpect(jsonPath("$[4].nextBooking.bookerId").value(authorTwo));

        long statements = statistics.getPrepareStatementCount();
        assertTrue(statements <= 5, "Expected <= 5 SQL statements for GET /items, got: " + statements);
    }

    @Test
    void concurrentDuplicateEmailRegistrationAllowsOnlyOneWinner() throws Exception {
        String baseEmail = "Race" + System.nanoTime() + "@Example.Org";

        List<Integer> statuses = runConcurrently(List.of(
                () -> mockMvc.perform(post("/users")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"First\",\"email\":\"" + baseEmail + "\"}"))
                        .andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(post("/users")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Second\",\"email\":\"" + baseEmail.toLowerCase() + "\"}"))
                        .andReturn().getResponse().getStatus()
        ));

        assertEquals(1L, statuses.stream().filter(code -> code == 200).count(), "Statuses: " + statuses);
        assertEquals(1L, statuses.stream().filter(code -> code == 409).count(), "Statuses: " + statuses);
    }

    @Test
    void optimisticLockPreventsLostUpdateOnItemAndUser() throws Exception {
        int ownerId = createUser("OptOwner", email());
        int itemId = createItem(ownerId, "Original", "Desc", true);

        Item firstRead = itemRepository.findById((long) itemId).orElseThrow();
        Item secondRead = itemRepository.findById((long) itemId).orElseThrow();

        firstRead.setName("UpdatedFirst");
        itemRepository.saveAndFlush(firstRead);

        secondRead.setAvailable(false);
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> itemRepository.saveAndFlush(secondRead));

        User userFirst = userRepository.findById((long) ownerId).orElseThrow();
        User userSecond = userRepository.findById((long) ownerId).orElseThrow();

        userFirst.setName("UserOne");
        userRepository.saveAndFlush(userFirst);

        userSecond.setName("UserTwo");
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> userRepository.saveAndFlush(userSecond));
    }

    @Test
    void concurrentCascadeDeleteWithMutualBookingsSucceedsWithout500() throws Exception {
        int userA = createUser("UserA", email());
        int userB = createUser("UserB", email());
        int itemA = createItem(userA, "ItemA", "DescA", true);
        int itemB = createItem(userB, "ItemB", "DescB", true);
        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);

        for (int i = 0; i < 30; i++) {
            LocalDateTime start = now.plusHours(1 + i * 2L);
            LocalDateTime end = start.plusHours(1);
            createBooking(userB, itemA, FORMATTER.format(start), FORMATTER.format(end));
            createBooking(userA, itemB, FORMATTER.format(start), FORMATTER.format(end));
        }

        List<Integer> statuses = runConcurrently(List.of(
                () -> mockMvc.perform(delete("/users/" + userA)).andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(delete("/users/" + userB)).andReturn().getResponse().getStatus()
        ));

        assertTrue(statuses.stream().noneMatch(code -> code >= 500), "Unexpected 5xx statuses: " + statuses);
        assertTrue(statuses.contains(200), "Expected at least one 200 status, got: " + statuses);
        assertTrue(statuses.stream().allMatch(code -> code == 200 || code == 404), "Statuses: " + statuses);
        assertTrue(userRepository.findById((long) userA).isEmpty(), "UserA must be deleted");
        assertTrue(userRepository.findById((long) userB).isEmpty(), "UserB must be deleted");
    }

    @Test
    void realUniqueEmailConstraintMapsToConflictAndOtherIntegrityViolationTo500() {
        String rawEmail = "Unique" + System.nanoTime() + "@Mail.Ru";
        User first = new User();
        first.setName("One");
        first.setEmail(rawEmail);
        first.setEmailNormalized(UserMapper.normalizeEmail(rawEmail));
        userRepository.saveAndFlush(first);

        User duplicate = new User();
        duplicate.setName("Two");
        duplicate.setEmail(rawEmail.toLowerCase());
        duplicate.setEmailNormalized(UserMapper.normalizeEmail(rawEmail));

        DataIntegrityViolationException realException = assertThrows(
                DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(duplicate)
        );
        ResponseEntity<Map<String, String>> emailConflict = errorHandler.handleDataIntegrityViolation(realException);
        assertEquals(HttpStatus.CONFLICT, emailConflict.getStatusCode());

        ResponseEntity<Map<String, String>> otherViolation = errorHandler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("violates foreign key constraint \"fk_items_owner\"")
        );
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, otherViolation.getStatusCode());
    }

    @Test
    void concurrentApproveAllowsOnlyOneWinner() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerId = createUser("Booker", email());
        int itemId = createItem(ownerId, "Линза", "50mm", true);
        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);
        int bookingId = createBooking(bookerId, itemId,
                FORMATTER.format(now.plusHours(1)), FORMATTER.format(now.plusHours(2)));

        List<Integer> statuses = runConcurrently(List.of(
                () -> mockMvc.perform(patch("/bookings/" + bookingId)
                                .header(USER_HEADER, ownerId)
                                .param("approved", "true"))
                        .andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(patch("/bookings/" + bookingId)
                                .header(USER_HEADER, ownerId)
                                .param("approved", "false"))
                        .andReturn().getResponse().getStatus()
        ));

        assertEquals(1L, statuses.stream().filter(code -> code == 200).count(), "Statuses: " + statuses);
        assertEquals(1L, statuses.stream().filter(code -> code == 400).count(), "Statuses: " + statuses);
    }

    @Test
    void concurrentOverlappingApproveAllowsOnlyOneWinner() throws Exception {
        int ownerId = createUser("Owner", email());
        int bookerOne = createUser("One", email());
        int bookerTwo = createUser("Two", email());
        int itemId = createItem(ownerId, "Статив", "Карбон", true);
        LocalDateTime now = LocalDateTime.ofInstant(BASE_INSTANT, ZONE);

        int firstBookingId = createBooking(bookerOne, itemId,
                FORMATTER.format(now.plusHours(1)), FORMATTER.format(now.plusHours(3)));
        int secondBookingId = createBooking(bookerTwo, itemId,
                FORMATTER.format(now.plusHours(2)), FORMATTER.format(now.plusHours(4)));

        List<Integer> statuses = runConcurrently(List.of(
                () -> mockMvc.perform(patch("/bookings/" + firstBookingId)
                                .header(USER_HEADER, ownerId)
                                .param("approved", "true"))
                        .andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(patch("/bookings/" + secondBookingId)
                                .header(USER_HEADER, ownerId)
                                .param("approved", "true"))
                        .andReturn().getResponse().getStatus()
        ));

        assertEquals(1L, statuses.stream().filter(code -> code == 200).count(), "Statuses: " + statuses);
        assertEquals(1L, statuses.stream().filter(code -> code == 400).count(), "Statuses: " + statuses);
    }

    private List<Integer> runConcurrently(List<Callable<Integer>> tasks) throws Exception {
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<Integer>> futures = tasks.stream()
                    .map(task -> executor.submit(() -> {
                        ready.countDown();
                        start.await(5, TimeUnit.SECONDS);
                        return task.call();
                    }))
                    .toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            return futures.stream()
                    .map(future -> {
                        try {
                            return future.get(10, TimeUnit.SECONDS);
                        } catch (Exception exception) {
                            throw new RuntimeException(exception);
                        }
                    })
                    .toList();
        } finally {
            executor.shutdownNow();
        }
    }

    private int createUser(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private int createItem(int userId, String name, String description, boolean available) throws Exception {
        MvcResult result = mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"" + name + "\",\"description\":\"" + description
                                + "\",\"available\":" + available + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private int createBooking(int bookerId, int itemId, String start, String end) throws Exception {
        MvcResult result = mockMvc.perform(post("/bookings")
                        .header(USER_HEADER, bookerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(itemId, start, end)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void approve(int ownerId, int bookingId, boolean approved) throws Exception {
        mockMvc.perform(patch("/bookings/" + bookingId)
                        .header(USER_HEADER, ownerId)
                        .param("approved", Boolean.toString(approved)))
                .andExpect(status().isOk());
    }

    private String bookingJson(int itemId, String start, String end) {
        return "{\"itemId\":" + itemId + ",\"start\":\"" + start + "\",\"end\":\"" + end + "\"}";
    }

    private String email() {
        return "booking" + System.nanoTime() + "@mail.ru";
    }

    @TestConfiguration
    static class ClockConfig {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(BASE_INSTANT, ZONE);
        }
    }

    static class MutableClock extends Clock {

        private volatile Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
