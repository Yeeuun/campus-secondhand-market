package com.campusmarket.m02item.service;

/**
 * M02 提供给 E（M08 管理员）的审核协作契约。
 * 通过只修改 audit_status；驳回等价于强制下架并记录原因。
 * 审核入口（POST /api/v1/admin/items/audit 等）由 E 提供，M02 不重复暴露管理员接口。
 */
public interface ItemAuditPort {

    void approve(Long itemId, Long adminId);

    void reject(Long itemId, Long adminId, String reason);
}
