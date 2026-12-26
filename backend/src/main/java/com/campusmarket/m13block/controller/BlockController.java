package com.campusmarket.m13block.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m13block.repository.BlockRepository.BlockedUser;
import com.campusmarket.m13block.service.BlockService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/blocks")
public class BlockController {
    public record BlockRequest(@Positive long blockedId) {}
    private final BlockService blocks;
    public BlockController(BlockService blocks) { this.blocks=blocks; }
    @PostMapping public ApiResponse<Void> block(@Valid @RequestBody BlockRequest request) { blocks.block(request.blockedId()); return ApiResponse.ok(null); }
    @GetMapping public ApiResponse<List<BlockedUser>> list() { return ApiResponse.ok(blocks.myBlocks()); }
    @DeleteMapping("/{blockedId}") public ApiResponse<Void> unblock(@PathVariable long blockedId) { blocks.unblock(blockedId); return ApiResponse.ok(null); }
}
