package ru.practicum.shareit.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailNormalized(String emailNormalized);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from User u where u.id = :userId")
    int deleteUserById(@Param("userId") long userId);
}
