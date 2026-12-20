package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.repository.LibraryNotificationRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class LibraryNotificationRetryLockTest {
    @Test
    void emailRetryQueryUsesPessimisticWriteLock() throws Exception {
        Method method = LibraryNotificationRepository.class.getMethod(
                "findEmailRetries", Collection.class, LocalDateTime.class, int.class, Pageable.class);

        Lock lock = method.getAnnotation(Lock.class);

        assertNotNull(lock);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lock.value());
    }

    @Test
    void smsRetryQueryUsesPessimisticWriteLock() throws Exception {
        Method method = LibraryNotificationRepository.class.getMethod(
                "findSmsRetries", Collection.class, LocalDateTime.class, int.class, Pageable.class);

        Lock lock = method.getAnnotation(Lock.class);

        assertNotNull(lock);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lock.value());
    }
}
