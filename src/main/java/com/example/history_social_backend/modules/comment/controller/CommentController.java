package com.example.history_social_backend.modules.comment.controller;

import com.example.history_social_backend.common.constant.ApiPaths;
import com.example.history_social_backend.common.response.ApiResponse;
import com.example.history_social_backend.common.response.PageResponse;
import com.example.history_social_backend.modules.comment.dto.CommentRequest;
import com.example.history_social_backend.modules.comment.dto.CommentResponse;
import com.example.history_social_backend.modules.comment.service.CommentQueryService;
import com.example.history_social_backend.modules.comment.service.CommentService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.COMMENTS)
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;
    private final CommentQueryService commentQueryService;

    @PostMapping
    public ApiResponse<CommentResponse> createComment(@Valid @RequestBody CommentRequest request) {
        return ApiResponse.success(commentService.createComment(request));
    }

    @GetMapping("/posts/{postId}")
    public ApiResponse<PageResponse<CommentResponse>> getCommentsByPost(@PathVariable UUID postId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success(commentQueryService.getCommentsByPostId(postId, page, size));
    }

    @DeleteMapping("/{commentId}")
    public ApiResponse<Void> deleteComment(@PathVariable UUID commentId) {
        return ApiResponse.success(commentService.deleteComment(commentId));
    }
}