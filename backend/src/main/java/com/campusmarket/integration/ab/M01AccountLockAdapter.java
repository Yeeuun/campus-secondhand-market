package com.campusmarket.integration.ab;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.AccountLockPort;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Component;

/**
 * 在调用方的可写事务内锁定 M01 账号行并返回实时状态，供 B 做封禁提交屏障。
 *
 * <p>A 侧的 {@link UserDirectoryService#lockAll} 为 {@code MANDATORY} 传播，要求调用方已有事务；
 * 多行按 ID 升序加锁，与全局锁顺序一致。A 侧异常（{@code M01Exception} 等）不在此翻译，
 * 交由 B 调用方按 fail-closed 兜底，与 {@link M01AccountStatusAdapter} 的异常传播策略保持一致。
 */
@Component
public class M01AccountLockAdapter implements AccountLockPort {

    private final UserDirectoryService users;

    public M01AccountLockAdapter(UserDirectoryService users) {
        this.users = users;
    }

    @Override
    public boolean isActiveLocked(Long userId) {
        if (userId == null || userId < 1) {
            return false;
        }
        List<UserDirectoryService.User> locked = users.lockAll(List.of(userId));
        UserDirectoryService.User user = locked.isEmpty() ? null : locked.get(0);
        return user != null && "active".equals(user.status());
    }

    @Override
    public Set<Long> lockActive(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Set.of();
        }
        // 先过滤掉已不存在的账号，避免单个失效订阅阻断商品发布；再由 A 的 lockAll 按 ID 升序加锁。
        TreeSet<Long> ordered = new TreeSet<>();
        for (Long id : userIds) {
            if (id != null && id > 0) {
                ordered.add(id);
            }
        }
        List<Long> existing = new ArrayList<>(ordered.size());
        for (Long id : ordered) {
            if (users.find(id) != null) {
                existing.add(id);
            }
        }
        if (existing.isEmpty()) {
            return Set.of();
        }
        List<UserDirectoryService.User> locked = users.lockAll(existing);
        Set<Long> active = new TreeSet<>();
        for (UserDirectoryService.User user : locked) {
            if ("active".equals(user.status())) {
                active.add(user.id());
            }
        }
        return active;
    }
}
