package com.campusmarket.m03search.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.support.CurrentUser;
import com.campusmarket.m03search.dto.FavoriteRequest;
import com.campusmarket.m03search.dto.FavoriteVO;
import com.campusmarket.m03search.service.FavoriteService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** M03 收藏入口。 */
@RestController
@RequestMapping("/api/v1/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;
    private final CurrentUser currentUser;

    public FavoriteController(FavoriteService favoriteService, CurrentUser currentUser) {
        this.favoriteService = favoriteService;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ApiResponse<Void> add(@Valid @RequestBody FavoriteRequest request, HttpSession session) {
        favoriteService.add(currentUser.requireUserId(session), request.itemId());
        return ApiResponse.ok(null);
    }

    @DeleteMapping
    public ApiResponse<Void> remove(@RequestParam Long itemId, HttpSession session) {
        favoriteService.remove(currentUser.requireUserId(session), itemId);
        return ApiResponse.ok(null);
    }

    @GetMapping
    public ApiResponse<PageResult<FavoriteVO>> list(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "12") int pageSize,
                                                    HttpSession session) {
        return ApiResponse.ok(favoriteService.list(currentUser.requireUserId(session), page, pageSize));
    }
}
