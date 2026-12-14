package ru.practicum.shareit.user;

import org.springframework.stereotype.Service;
import ru.practicum.shareit.exception.ConflictException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.exception.ValidationException;
import ru.practicum.shareit.user.dto.UserDto;

@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    public UserServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDto create(UserDto userDto) {
        String email = userDto.getEmail().trim();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("Пользователь с email " + email + " уже существует");
        }
        userDto.setEmail(email);
        userDto.setName(userDto.getName().trim());
        return UserMapper.toUserDto(userRepository.save(UserMapper.toUser(userDto)));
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
            if (email.isBlank() || !email.contains("@")) {
                throw new ValidationException("Некорректный email");
            }
            userRepository.findByEmail(email)
                    .filter(other -> !other.getId().equals(userId))
                    .ifPresent(other -> {
                        throw new ConflictException("Пользователь с email " + email + " уже существует");
                    });
            user.setEmail(email);
        }
        return UserMapper.toUserDto(user);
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
        userRepository.deleteById(userId);
    }
}
