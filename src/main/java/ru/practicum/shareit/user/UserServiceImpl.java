package ru.practicum.shareit.user;

import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import ru.practicum.shareit.exception.ConflictException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.exception.ValidationException;
import ru.practicum.shareit.user.dto.UserDto;

import java.sql.SQLException;

@Service
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private static final int MAX_DELETE_ATTEMPTS = 5;
    private static final long RETRY_BACKOFF_MS = 10L;

    private final UserRepository userRepository;

    private final TransactionTemplate transactionTemplate;

    public UserServiceImpl(UserRepository userRepository, PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    @Transactional
    public UserDto create(UserDto userDto) {
        User user = UserMapper.toUser(userDto);
        if (userRepository.findByEmailNormalized(user.getEmailNormalized()).isPresent()) {
            throw new ConflictException("Пользователь с email " + user.getEmail() + " уже существует");
        }
        return UserMapper.toUserDto(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserDto update(long userId, UserDto userDto) {
        User user = getUserOrThrow(userId);
        String newName = null;
        if (userDto.getName() != null) {
            if (userDto.getName().isBlank()) {
                throw new ValidationException("Имя не может быть пустым");
            }
            newName = userDto.getName().trim();
        }
        String newEmail = null;
        String newEmailNormalized = null;
        if (userDto.getEmail() != null) {
            String email = userDto.getEmail().trim();
            if (email.isBlank()) {
                throw new ValidationException("Email не может быть пустым");
            }
            String normalized = UserMapper.normalizeEmail(email);
            userRepository.findByEmailNormalized(normalized)
                    .filter(other -> !other.getId().equals(userId))
                    .ifPresent(other -> {
                        throw new ConflictException("Пользователь с email " + email + " уже существует");
                    });
            newEmail = email;
            newEmailNormalized = normalized;
        }
        if (newName != null) {
            user.setName(newName);
        }
        if (newEmail != null) {
            user.setEmail(newEmail);
            user.setEmailNormalized(newEmailNormalized);
        }
        return UserMapper.toUserDto(userRepository.saveAndFlush(user));
    }

    @Override
    public UserDto getById(long userId) {
        return UserMapper.toUserDto(getUserOrThrow(userId));
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void delete(long userId) {
        for (int attempt = 1; attempt <= MAX_DELETE_ATTEMPTS; attempt++) {
            try {
                Integer deleted = transactionTemplate.execute(status -> userRepository.deleteUserById(userId));
                if (deleted == null || deleted == 0) {
                    throw new NotFoundException("Пользователь с id=" + userId + " не найден");
                }
                return;
            } catch (RuntimeException exception) {
                if (!isRetryableLockFailure(exception) || attempt == MAX_DELETE_ATTEMPTS) {
                    throw exception;
                }
                pauseBeforeRetry(attempt);
            }
        }
    }

    private boolean isRetryableLockFailure(Throwable throwable) {
        if (throwable instanceof CannotAcquireLockException || throwable instanceof PessimisticLockingFailureException) {
            return true;
        }
        Throwable cause = throwable;
        while (cause != null) {
            if (cause instanceof SQLException sqlException) {
                String sqlState = sqlException.getSQLState();
                if ("40P01".equals(sqlState) || "40001".equals(sqlState)) {
                    return true;
                }
            }
            cause = cause.getCause();
        }
        return false;
    }

    private void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BACKOFF_MS * attempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Операция удаления пользователя прервана", interrupted);
        }
    }

    private User getUserOrThrow(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
    }
}
