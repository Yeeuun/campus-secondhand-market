package com.campusmarket.m02item.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.dto.ItemDetailVO;
import com.campusmarket.m02item.dto.ItemQuery;
import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemSaveResult;
import com.campusmarket.m02item.dto.ItemStatusRequest;
import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.service.ItemPublishFacade;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.support.CurrentUser;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * M02 商品发布与三态管理 / M03 商品检索的 HTTP 入口。
 * 管理员审核与强制下架不在此暴露：按 SRS，审核入口由 M08（E）提供，E 通过 ItemAuditPort /
 * ItemGovernancePort 调用 M02 的 Service。
 */
@RestController
@RequestMapping("/api/v1/items")
public class ItemController {

    private final ItemService itemService;
    private final ItemPublishFacade itemPublishFacade;
    private final CurrentUser currentUser;

    public ItemController(ItemService itemService, ItemPublishFacade itemPublishFacade, CurrentUser currentUser) {
        this.itemService = itemService;
        this.itemPublishFacade = itemPublishFacade;
        this.currentUser = currentUser;
    }

    /** FR-P1-02-01/02：发布商品，先发后审，返回商品 ID 与状态。 */
    @PostMapping
    public ApiResponse<ItemSaveResult> publish(@Valid @RequestBody ItemSaveRequest request,
                                               HttpSession session) {
        Long userId = currentUser.requireUserId(session);
        return ApiResponse.ok(itemPublishFacade.publish(request, userId));
    }

    /** BR-P1-02-01：仅在售或卖家自主下架的商品可编辑。 */
    @PutMapping("/{id}")
    public ApiResponse<ItemSaveResult> update(@PathVariable Long id,
                                              @Valid @RequestBody ItemSaveRequest request,
                                              HttpSession session) {
        Long userId = currentUser.requireUserId(session);
        return ApiResponse.ok(itemService.update(id, request, userId));
    }

    /** FR-P1-03-01/05：检索在售商品，支持关键词、分类、价格区间与成色多选；按 M13 拉黑关系过滤卖家。 */
    @GetMapping
    public ApiResponse<PageResult<ItemCardVO>> list(ItemQuery query, HttpSession session) {
        Long userId = currentUser.requireUserId(session);
        return ApiResponse.ok(itemService.list(query, userId));
    }

    /** FR-P1-02-03：我的发布，包含已售与已下架。 */
    @GetMapping("/mine")
    public ApiResponse<PageResult<ItemCardVO>> mine(ItemQuery query, HttpSession session) {
        Long userId = currentUser.requireUserId(session);
        return ApiResponse.ok(itemService.listMine(query, userId));
    }

    /** FR-P1-01-06：供 A 模块组装个人主页，返回在售与历史已售。 */
    @GetMapping("/by-seller/{sellerId}")
    public ApiResponse<PageResult<ItemCardVO>> bySeller(@PathVariable Long sellerId,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "12") int pageSize,
                                                        HttpSession session) {
        currentUser.requireUserId(session);
        return ApiResponse.ok(itemService.listBySeller(sellerId, status, page, pageSize));
    }

    /** FR-P1-03-03：详情，已售与下架商品仅卖家、关联订单用户与管理员可见。 */
    @GetMapping("/{id}")
    public ApiResponse<ItemDetailVO> detail(@PathVariable Long id, HttpSession session) {
        Long userId = currentUser.requireUserId(session);
        return ApiResponse.ok(itemService.detail(id, userId, currentUser.isAdmin(userId, session)));
    }

    /** AC-P1-02-3：卖家自主上下架。 */
    @PutMapping("/{id}/status")
    public ApiResponse<Void> changeStatus(@PathVariable Long id,
                                          @Valid @RequestBody ItemStatusRequest request,
                                          HttpSession session) {
        Long userId = currentUser.requireUserId(session);
        if ("on_shelf".equals(request.action())) {
            itemService.onShelf(id, userId);
        } else {
            itemService.sellerOffShelf(id, userId);
        }
        return ApiResponse.ok(null);
    }
}
