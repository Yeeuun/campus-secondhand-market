package com.campusmarket.m04order.service;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class M01OrderIdentityAdapter implements OrderIdentityPort {
    private final CurrentUserService current;
    private final UserDirectoryService users;
    public M01OrderIdentityAdapter(CurrentUserService current, UserDirectoryService users) { this.current = current; this.users = users; }
    public Long currentUserId() { return current.requireCurrentUserId(); }
    public Map<Long, String> publicNicknames(Collection<Long> userIds) {
        var result = new HashMap<Long, String>();
        for (long id : new TreeSet<>(userIds)) {
            var user = users.find(id);
            if (user != null && user.nickname() != null && !user.nickname().isBlank())
                result.put(id, user.nickname());
        }
        return Map.copyOf(result);
    }
    public void requireActiveAccount(long userId) { current.requireActive(userId); }
    public void lockAndRequireActiveAccounts(Collection<Long> userIds) {
        lockAccountsAndRequireActive(userIds, userIds);
    }
    public void lockAccountsAndRequireActive(Collection<Long> userIds, Collection<Long> requiredActiveIds) {
        if (userIds == null || userIds.isEmpty() || userIds.stream().anyMatch(id -> id == null || id < 1))
            throw new IllegalArgumentException("Positive account IDs required");
        var expected = new TreeSet<>(userIds);
        if (requiredActiveIds == null || requiredActiveIds.stream().anyMatch(id -> id == null || id < 1)
                || !expected.containsAll(requiredActiveIds)) throw new IllegalArgumentException("Invalid active account scope");
        var required = new TreeSet<>(requiredActiveIds);
        var locked = users.lockAll(expected);
        if (locked == null || locked.size() != expected.size())
            throw new M01Exception(503, "DEPENDENCY_UNAVAILABLE", "账号状态服务暂不可用");
        var actual = new TreeSet<Long>();
        for (var user : locked) {
            if (user == null || !expected.contains(user.id()) || !actual.add(user.id()))
                throw new M01Exception(503, "DEPENDENCY_UNAVAILABLE", "账号状态服务暂不可用");
            if (required.contains(user.id()) && !"active".equals(user.status()))
                throw new M01Exception(403, "ACCOUNT_BANNED", "交易账号不可用");
        }
    }
}
