package com.deepinterview.user.service;

import com.deepinterview.user.domain.AppUser;
import com.deepinterview.user.domain.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserServiceTests {

    @Autowired
    private UserService userService;

    @Test
    void registerCreatesLocalUserWithHashedPassword() {
        AppUser created = userService.register("NewUser@Example.com", "password123", "New User");

        assertThat(created).isNotNull();
        assertThat(created.id()).isNotNull();
        assertThat(created.email()).isEqualTo("newuser@example.com");
        assertThat(created.passwordHash()).isNotEqualTo("password123").startsWith("$2");
        assertThat(created.displayName()).isEqualTo("New User");
    }

    @Test
    void registerRejectsDuplicateEmailIgnoringCase() {
        userService.register("dup@example.com", "password123", null);

        assertThatThrownBy(() -> userService.register("DUP@example.com", "other-password", null))
                .isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void updateProfileNormalizesBlankValuesAndKeepsEmail() {
        AppUser created = userService.register("profile@example.com", "password123", null);

        CurrentUser updated = userService.updateProfile(created.id(), "  我的显示名  ", "   ");
        CurrentUser cleared = userService.updateProfile(created.id(), "   ", "   ");

        assertThat(updated.displayName()).isEqualTo("我的显示名");
        assertThat(updated.bio()).isNull();
        assertThat(updated.email()).isEqualTo("profile@example.com");
        assertThat(cleared.displayName()).isNull();
    }
}
