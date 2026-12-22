package com.campusmarket.m11wanted;

import com.campusmarket.m02item.service.CategoryQueryPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 求购用户侧状态机与归属校验单元测试。 */
class WantedPostServiceTest {

    private final WantedPostRepository repository = mock(WantedPostRepository.class);
    private final CategoryQueryPort categories = mock(CategoryQueryPort.class);
    private WantedPostService service;

    @BeforeEach
    void setUp() {
        @SuppressWarnings("unchecked")
        ObjectProvider<CategoryQueryPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(categories);
        when(categories.exists(anyLong())).thenReturn(true);
        when(categories.findName(anyLong())).thenReturn("教材书籍");
        service = new WantedPostService(repository, provider);
    }

    private static WantedPost post(long id, long buyerId, String status) {
        return new WantedPost(id, buyerId, 1L, 2, "求购高数教材", new BigDecimal("30.00"), "九成新以上",
                status, LocalDateTime.now(), LocalDateTime.now());
    }

    private static WantedPostRequest request(String title) {
        return new WantedPostRequest(title, 1L, new BigDecimal("30.00"), "九成新以上，可面交", 2);
    }

    @Test
    @DisplayName("发布求购默认 open 并返回分类名与成色期望；标题与描述去除首尾空白")
    void createTrimsAndReturnsOpenPost() {
        when(repository.insert(82L, 1L, 2, "求购高数教材", new BigDecimal("30.00"), "九成新以上，可面交")).thenReturn(9L);
        when(repository.findById(9L)).thenReturn(post(9L, 82L, WantedPost.STATUS_OPEN));

        WantedPostVO vo = service.create(82L, request("  求购高数教材  "));

        assertEquals(9L, vo.id());
        assertEquals("open", vo.status());
        assertEquals("教材书籍", vo.categoryName());
        assertEquals(2, vo.conditionExpectation());
        verify(repository).insert(82L, 1L, 2, "求购高数教材", new BigDecimal("30.00"), "九成新以上，可面交");
    }

    @Test
    @DisplayName("本人关闭后可从 closed 重开；管理员 off_shelf 不可重开")
    void reopenAllowsClosedButRejectsOffShelf() {
        when(repository.findByIdForUpdate(9L))
                .thenReturn(post(9L, 82L, WantedPost.STATUS_CLOSED))
                .thenReturn(post(9L, 82L, WantedPost.STATUS_OFF_SHELF));
        when(repository.reopenByOwner(9L, 82L)).thenReturn(1);
        when(repository.findById(9L)).thenReturn(post(9L, 82L, WantedPost.STATUS_OPEN));

        WantedPostVO reopened = service.reopen(82L, 9L);
        assertEquals("open", reopened.status());

        BizException error = assertThrows(BizException.class, () -> service.reopen(82L, 9L));
        assertEquals(ErrorCode.WANTED_POST_STATE_CONFLICT, error.getErrorCode());
        verify(repository).reopenByOwner(9L, 82L);
    }

    @Test
    @DisplayName("管理员下架后的帖子不能编辑或关闭，也不能通过更新方法恢复")
    void offShelfPostCannotBeEditedOrClosed() {
        when(repository.findByIdForUpdate(9L)).thenReturn(post(9L, 82L, WantedPost.STATUS_OFF_SHELF));

        BizException edit = assertThrows(BizException.class, () -> service.update(82L, 9L, request("求购高数教材")));
        BizException close = assertThrows(BizException.class, () -> service.close(82L, 9L));

        assertEquals(ErrorCode.WANTED_POST_STATE_CONFLICT, edit.getErrorCode());
        assertEquals(ErrorCode.WANTED_POST_STATE_CONFLICT, close.getErrorCode());
        verify(repository, never()).updateContent(anyLong(), anyLong(), anyLong(), any(), any(), any(), any());
        verify(repository, never()).closeByOwner(anyLong(), anyLong());
    }

    @Test
    @DisplayName("只能操作本人的求购帖，他人操作返回 403")
    void otherUserCannotMutatePost() {
        when(repository.findByIdForUpdate(9L)).thenReturn(post(9L, 82L, WantedPost.STATUS_CLOSED));

        BizException error = assertThrows(BizException.class, () -> service.reopen(83L, 9L));

        assertEquals(ErrorCode.FORBIDDEN, error.getErrorCode());
        verify(repository, never()).reopenByOwner(anyLong(), anyLong());
    }

    @Test
    @DisplayName("重复重开 open 帖子幂等返回，不执行更新")
    void reopenOpenPostIsIdempotent() {
        when(repository.findByIdForUpdate(9L)).thenReturn(post(9L, 82L, WantedPost.STATUS_OPEN));

        WantedPostVO vo = service.reopen(82L, 9L);

        assertEquals("open", vo.status());
        verify(repository, never()).reopenByOwner(anyLong(), anyLong());
    }

    @Test
    @DisplayName("标题、预算、分类、描述校验非法时返回 400")
    void validatesRequestFields() {
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(BizException.class,
                () -> service.create(82L, new WantedPostRequest("a", 1L, BigDecimal.ONE, "描述"))).getErrorCode());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(BizException.class,
                () -> service.create(82L, new WantedPostRequest("求购教材", 1L, new BigDecimal("1.234"), "描述"))).getErrorCode());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(BizException.class,
                () -> service.create(82L, new WantedPostRequest("求购教材", 1L, new BigDecimal("-1"), "描述"))).getErrorCode());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(BizException.class,
                () -> service.create(82L, new WantedPostRequest("求购教材", 1L, BigDecimal.ONE, "   "))).getErrorCode());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(BizException.class,
                () -> service.create(82L, new WantedPostRequest("求购教材", 0L, BigDecimal.ONE, "描述"))).getErrorCode());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(BizException.class,
                () -> service.create(82L, new WantedPostRequest("求购教材", 1L, BigDecimal.ONE, "描述", 5))).getErrorCode());
    }

    @Test
    @DisplayName("分类不存在时返回 CATEGORY_NOT_FOUND")
    void rejectsMissingCategory() {
        when(categories.exists(1L)).thenReturn(false);

        BizException error = assertThrows(BizException.class, () -> service.create(82L, request("求购教材")));

        assertEquals(ErrorCode.CATEGORY_NOT_FOUND, error.getErrorCode());
        verify(repository, never()).insert(anyLong(), anyLong(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("求购广场只展示 open 列表，我的求购包含本人所有状态")
    void listsOpenAndMine() {
        when(repository.listOpen()).thenReturn(List.of(post(9L, 82L, WantedPost.STATUS_OPEN)));
        when(repository.listByBuyer(82L)).thenReturn(List.of(post(9L, 82L, WantedPost.STATUS_OFF_SHELF)));

        assertEquals(List.of("open"), service.listOpen().stream().map(WantedPostVO::status).toList());
        assertEquals(List.of("off_shelf"), service.listMine(82L).stream().map(WantedPostVO::status).toList());
    }
}