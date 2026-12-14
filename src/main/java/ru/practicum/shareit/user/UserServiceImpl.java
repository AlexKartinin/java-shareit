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
        String email = userDto.getEmail().trim();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("Пользователь с email " + email + " уже существует");
        }
        User user = UserMapper.toUser(userDto);
        user.setName(userDto.getName().trim());
        user.setEmail(email);
        return UserMapper.toUserDto(userRepository.save(user));
    }

    @Override
    public UserDto update(long userId, UserDto userDto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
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
        return userRepository.findById(userId)
                .map(UserMapper::toUserDto)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
    }

    @Override
    public void delete(long userId) {
        if (userRepository.findById(userId).isEmpty()) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }
        itemRepository.deleteByOwnerId(userId);
        userRepository.deleteById(userId);
    }
}
