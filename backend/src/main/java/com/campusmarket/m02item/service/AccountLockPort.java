package com.campusmarket.m02item.service;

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
}
