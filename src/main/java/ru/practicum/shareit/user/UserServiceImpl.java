package ru.practicum.shareit.user;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.practicum.shareit.exception.ConflictException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.exception.ValidationException;
import ru.practicum.shareit.item.ItemRepository;
import ru.practicum.shareit.user.dto.UserDto;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    private final ItemRepository itemRepository;

    @Override
    public UserDto create(UserDto userDto) {
        User user = UserMapper.toUser(userDto);
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            throw new ConflictException("Пользователь с email " + user.getEmail() + " уже существует");
        }
        return UserMapper.toUserDto(userRepository.save(user));
    }

    @Override
    public UserDto update(long userId, UserDto userDto) {
        User user = getUserOrThrow(userId);
        if (userDto.getName() != null) {
            if (userDto.getName().isBlank()) {
                throw new ValidationException("Имя не может быть пустым");
            }
            user.setName(userDto.getName().trim());
        }
        if (userDto.getEmail() != null) {
            String email = userDto.getEmail().trim();
            if (email.isBlank()) {
                throw new ValidationException("Email не может быть пустым");
            }
            userRepository.findByEmail(email)
                    .filter(other -> !other.getId().equals(userId))
                    .ifPresent(other -> {
                        throw new ConflictException("Пользователь с email " + email + " уже существует");
                    });
            user.setEmail(email);
        }
        return UserMapper.toUserDto(userRepository.save(user));
    }

    @Override
    public UserDto getById(long userId) {
        return UserMapper.toUserDto(getUserOrThrow(userId));
    }

    @Override
    public void delete(long userId) {
        getUserOrThrow(userId);
        itemRepository.deleteByOwnerId(userId);
        userRepository.deleteById(userId);
    }

    private User getUserOrThrow(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
    }
}
