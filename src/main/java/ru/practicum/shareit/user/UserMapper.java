package ru.practicum.shareit.user;

import ru.practicum.shareit.user.dto.UserDto;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserDto toUserDto(User user) {
        return new UserDto(user.getId(), user.getName(), user.getEmail());
    }

    public static User toUser(UserDto userDto) {
        User user = new User();
        user.setName(trim(userDto.getName()));
        user.setEmail(trim(userDto.getEmail()));
        return user;
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
