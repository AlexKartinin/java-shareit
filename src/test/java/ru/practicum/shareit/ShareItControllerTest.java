package ru.practicum.shareit;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:shareit_ctrl;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
class ShareItControllerTest {

    private static final String USER_HEADER = "X-Sharer-User-Id";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createAndGetUser() throws Exception {
        String email = email();
        MvcResult result = mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ivan\",\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("Ivan"))
                .andExpect(jsonPath("$.email").value(email))
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id").toString();

        mockMvc.perform(get("/users/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(Integer.parseInt(id)))
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void rejectUserWithoutEmailInvalidEmailAndDuplicateIgnoringCase() throws Exception {
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ivan\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ivan\",\"email\":\"user.com\"}"))
                .andExpect(status().isBadRequest());

        String email = "Case" + System.nanoTime() + "@Mail.Ru";
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ivan\",\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Petr\",\"email\":\"" + email.toLowerCase() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void updateUserPartiallyPreservesRollbackAndAllowsOwnCaseChange() throws Exception {
        String firstEmail = "First" + System.nanoTime() + "@mail.ru";
        String secondEmail = email();
        int firstId = createUser("Anna", firstEmail);
        int secondId = createUser("Boris", secondEmail);
        String newName = "AnnaNew";
        String newEmail = "New" + System.nanoTime() + "@Mail.ru";

        mockMvc.perform(patch("/users/" + firstId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + newName + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.name").value(newName))
                .andExpect(jsonPath("$.email").value(firstEmail));

        mockMvc.perform(patch("/users/" + firstId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + newEmail + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newEmail))
                .andExpect(jsonPath("$.name").value(newName));

        mockMvc.perform(patch("/users/" + firstId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + newEmail.toLowerCase() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newEmail.toLowerCase()));

        mockMvc.perform(patch("/users/" + secondId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Other\",\"email\":\"" + newEmail.toUpperCase() + "\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/users/" + secondId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Boris"))
                .andExpect(jsonPath("$.email").value(secondEmail));
    }

    @Test
    void deleteUser() throws Exception {
        int id = createUser("Delete", email());
        int itemId = createItem(id, "Перфоратор", "Ударный", true);

        mockMvc.perform(delete("/users/" + id))
                .andExpect(status().isOk());
        mockMvc.perform(get("/users/" + id))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/items/" + itemId))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/users/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectUserValidationLengthAndNotFoundEdgeCases() throws Exception {
        int id = createUser("Valid", email());
        String tooLongName = "a".repeat(256);
        String tooLongEmail = "a".repeat(505) + "@mail.ru";

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \",\"email\":\"" + email() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + tooLongName + "\",\"email\":\"" + email() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"LongEmail\",\"email\":\"" + tooLongEmail + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/users/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/users/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + tooLongName + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/users/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/users/999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ghost\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(get("/users/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(not(containsString("java.lang"))));

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(not(containsString("JSON parse error"))));

        mockMvc.perform(put("/users/" + id))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(post("/users")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void createItemTrimsFieldsAndRejectsBadRequests() throws Exception {
        int userId = createUser("  Owner  ", email());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"  Дрель  \",\"description\":\"  Мощная  \",\"available\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("Дрель"))
                .andExpect(jsonPath("$.description").value("Мощная"))
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Дрель\",\"description\":\"Мощная\",\"available\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, 999999)
                        .content("{\"name\":\"Дрель\",\"description\":\"Мощная\",\"available\":true}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"Дрель\",\"description\":\"Мощная\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"\",\"description\":\"Аккумуляторная отвертка\",\"available\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"Отвертка\",\"available\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"" + "x".repeat(256)
                                + "\",\"description\":\"Описание\",\"available\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, userId)
                        .content("{\"name\":\"Имя\",\"description\":\"" + "x".repeat(2049)
                                + "\",\"available\":true}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateItemOnlyByOwnerAndOnlyGivenFields() throws Exception {
        int ownerId = createUser("Owner", email());
        int otherId = createUser("Other", email());
        int itemId = createItem(ownerId, "Старое", "Описание", true);

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"name\":\"Новое\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Новое"))
                .andExpect(jsonPath("$.description").value("Описание"))
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"available\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.name").value("Новое"));

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Чужое\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, otherId)
                        .content("{\"name\":\"Чужое\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/items/" + itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Новое"));

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"description\":\"Новое описание\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Новое описание"))
                .andExpect(jsonPath("$.name").value("Новое"));

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"name\":\"" + "x".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"description\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"description\":\"" + "x".repeat(2049) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(patch("/items/" + itemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, 999999)
                        .content("{\"name\":\"Несуществующий\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/items/999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(USER_HEADER, ownerId)
                        .content("{\"name\":\"Нет вещи\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/items/999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void ownerSeesOnlyOwnItems() throws Exception {
        int ownerId = createUser("Owner", email());
        int otherId = createUser("Other", email());
        createItem(ownerId, "Одна", "Первая", true);
        createItem(ownerId, "Две", "Вторая", true);
        createItem(otherId, "Чужая", "Не его", true);

        mockMvc.perform(get("/items").header(USER_HEADER, ownerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Одна"))
                .andExpect(jsonPath("$[1].name").value("Две"));

        mockMvc.perform(get("/items").header(USER_HEADER, otherId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        int emptyOwnerId = createUser("EmptyOwner", email());
        mockMvc.perform(get("/items").header(USER_HEADER, emptyOwnerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/items").header(USER_HEADER, 999999))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchFindsAvailableItemsLiterallyIgnoringCase() throws Exception {
        int ownerId = createUser("Owner", email());
        String suffix = String.valueOf(System.nanoTime());
        String token = "дрель" + suffix;
        String descToken = "бетон" + suffix;
        String percentToken = "скидка100%" + suffix;
        String underscoreToken = "код_" + suffix;
        createItem(ownerId, "Моя " + token, "Обычная " + descToken, true);
        createItem(ownerId, "Скрытая " + token, "Недоступна " + descToken, false);
        createItem(ownerId, "Акция " + percentToken, "Условие " + underscoreToken, true);
        createItem(ownerId, "Ложная 100XYZ" + suffix, "Ложный кодA" + suffix, true);

        mockMvc.perform(get("/items/search").param("text", token.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Моя " + token));

        mockMvc.perform(get("/items/search").param("text", "  " + descToken.toUpperCase() + "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Моя " + token));

        mockMvc.perform(get("/items/search").param("text", "100%" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Акция " + percentToken));

        mockMvc.perform(get("/items/search").param("text", "код_" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Акция " + percentToken));

        mockMvc.perform(get("/items/search").param("text", "кодX" + suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/items/search").param("text", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/items/search").param("text", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/items/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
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

    private String email() {
        return "user" + System.nanoTime() + "@mail.ru";
    }
}
