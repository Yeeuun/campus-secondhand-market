package com.campusmarket.integration.ab;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.AccountStatusPort;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class M01AccountStatusAdapterTest {
    private final UserDirectoryService users = new UserDirectoryService(null) {
        @Override public User find(long id) {
            return switch ((int) id) {
                case 7 -> new User(id, "synthetic", null, accountStatus);
                case 404 -> null;
                case 500 -> throw new org.springframework.dao.DataAccessResourceFailureException("synthetic database failure");
                default -> throw new AssertionError("Unexpected id " + id);
            };
        }
    };
    private final AccountStatusPort port = new M01AccountStatusAdapter(users);
    private String accountStatus = "active";

    @Test void activeAccountIsActive() {
        assertThat(port.isActive(7L)).isTrue();
    }

    @Test void bannedAccountIsInactive() {
        accountStatus = "banned";
        assertThat(port.isActive(7L)).isFalse();
    }

    @Test void missingAccountIsInactive() {
        assertThat(port.isActive(404L)).isFalse();
    }

    @Test void invalidIdsAreInactiveWithoutQuery() {
        assertThat(port.isActive(null)).isFalse();
        assertThat(port.isActive(0L)).isFalse();
        assertThat(port.isActive(-1L)).isFalse();
    }

    @Test void databaseFailurePropagates() {
        assertThatThrownBy(() -> port.isActive(500L))
                .isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
    }
}
