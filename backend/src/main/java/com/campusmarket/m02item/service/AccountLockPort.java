package com.campusmarket.m02item.service;

import java.util.Collection;
import java.util.Set;

/**
 * A（M01 账号）提供给 B 的带行锁账号状态契约。
 *
 * <p>与 {@link AccountStatusPort} 的区别：本端口要求调用方已开启可写事务，
 * 在事务内锁定账号行后再返回状态，用于发布、重新上架等写入入口的封禁提交屏障，
 * 避免「查状态 → 写库」窗口内被并发封禁（TOCTOU）。账号行锁随调用方事务提交才释放。
 *
 * <p>未提供实现时由调用方按 {@code m02-standalone} 模式降级放行，正式环境 fail-closed。
 */
public interface AccountLockPort {

    /**
     * 在当前可写事务内锁定账号行并返回是否可用（未封禁、未注销）。
     * 账号不存在或状态不可用返回 false；A 侧依赖异常由调用方捕获后按 503 fail-closed 处理。
     *
     * @param userId 账号 ID，必须为正整数
     * @return 账号可用返回 true，否则 false
     */
    boolean isActiveLocked(Long userId);

    /**
     * 在当前可写事务内按用户 ID 升序一次性预锁全部相关账号行，返回其中状态为 active 的用户 ID。
     * 用于商品发布先锁定「卖家 + 所有匹配订阅收件人」再写库，保证整个事务范围内的加锁顺序一致。
     * 已不存在的用户会被忽略（例如失效订阅仍指向旧账号），其余存在账号全部按升序锁定。
     *
     * @param userIds 相关用户 ID 集合；允许为空
     * @return 已锁定且状态可用的用户 ID 集合
     */
    Set<Long> lockActive(Collection<Long> userIds);
}