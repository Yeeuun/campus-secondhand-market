package com.campusmarket.m11wanted;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.support.CurrentUser;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * M11 求购用户侧入口：发布、编辑、展示与本人关闭/重开。
 * 管理员强制下架由 M08 的 /api/v1/admin/wanted-posts/{id}/force-close 处理，
 * 处置后的 off_shelf 帖子不能通过本控制器任何用户入口恢复。
 */
@RestController
@RequestMapping("/api/v1/wanted-posts")
public class WantedPostController {

    private final WantedPostService wantedPostService;
    private final CurrentUser currentUser;

    public WantedPostController(WantedPostService wantedPostService, CurrentUser currentUser) {
        this.wantedPostService = wantedPostService;
        this.currentUser = currentUser;
    }

    /** 求购广场：仅展示求购中（open）的帖子。保留原有全量列表，兼容既有调用方。 */
    @GetMapping
    public ApiResponse<List<WantedPostVO>> list(HttpSession session) {
        currentUser.requireUserId(session);
        return ApiResponse.ok(wantedPostService.listOpen());
    }

    /** 求购广场分页（SRS 6.2）：?page=1&size=20，返回 items / total / page / pageSize。 */
    @GetMapping("/page")
    public ApiResponse<PageResult<WantedPostVO>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpSession session) {
        currentUser.requireUserId(session);
        return ApiResponse.ok(wantedPostService.listOpenPage(page, size));
    }

    /** 我的求购：本人全部状态（open / closed / off_shelf）。 */
    @GetMapping("/mine")
    public ApiResponse<List<WantedPostVO>> mine(HttpSession session) {
        return ApiResponse.ok(wantedPostService.listMine(currentUser.requireUserId(session)));
    }

    /** 求购详情 Top 5 在售商品撮合（本地分类 + 关键词降级，不阻塞于外部模型）。 */
    @GetMapping("/{id}/matches")
    public ApiResponse<List<ItemCardVO>> matches(@PathVariable Long id, HttpSession session) {
        Long viewerId = currentUser.requireUserId(session);
        return ApiResponse.ok(wantedPostService.matches(id, viewerId));
    }

    /** 卖家发布新商品时推荐匹配求购需求（本地规则评分）。 */
    @GetMapping("/recommendations")
    public ApiResponse<List<WantedPostVO>> recommendations(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) BigDecimal price,
            @RequestParam(required = false) Integer condition,
            HttpSession session) {
        Long sellerId = currentUser.requireUserId(session);
        return ApiResponse.ok(wantedPostService.recommendForItem(
                sellerId, categoryId, title, description, price, condition));
    }

    /** 我有闲置，联系买家：创建或复用与求购发布人的 M05 站内会话。 */
    @PostMapping("/{id}/contact")
    public ApiResponse<WantedContactVO> contact(@PathVariable Long id, HttpSession session) {
        return ApiResponse.ok(wantedPostService.contactBuyer(currentUser.requireUserId(session), id));
    }

    /** 详情：保留状态字段，管理员下架后用户侧可显示「已下架」并隐藏重开入口。 */
    @GetMapping("/{id}")
    public ApiResponse<WantedPostVO> detail(@PathVariable Long id, HttpSession session) {
        currentUser.requireUserId(session);
        return ApiResponse.ok(wantedPostService.detail(id));
    }

    @PostMapping
    public ApiResponse<WantedPostVO> create(@Valid @RequestBody WantedPostRequest request,
                                            HttpSession session) {
        return ApiResponse.ok(wantedPostService.create(currentUser.requireUserId(session), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<WantedPostVO> update(@PathVariable Long id,
                                            @Valid @RequestBody WantedPostRequest request,
                                            HttpSession session) {
        return ApiResponse.ok(wantedPostService.update(currentUser.requireUserId(session), id, request));
    }

    /** 本人主动关闭：open → closed。 */
    @PutMapping("/{id}/close")
    public ApiResponse<WantedPostVO> close(@PathVariable Long id, HttpSession session) {
        return ApiResponse.ok(wantedPostService.close(currentUser.requireUserId(session), id));
    }

    /** 本人重开：仅 closed → open；off_shelf 返回 409，不能重开。 */
    @PutMapping("/{id}/reopen")
    public ApiResponse<WantedPostVO> reopen(@PathVariable Long id, HttpSession session) {
        return ApiResponse.ok(wantedPostService.reopen(currentUser.requireUserId(session), id));
    }
}