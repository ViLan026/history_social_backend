
package com.example.history_social_backend.modules.search.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.history_social_backend.common.constant.ApiPaths;
import com.example.history_social_backend.common.response.ApiResponse;
import com.example.history_social_backend.common.response.PageResponse;
import com.example.history_social_backend.modules.search.dto.response.PostSearchResponse;
import com.example.history_social_backend.modules.search.dto.response.SearchAllResponse;
import com.example.history_social_backend.modules.search.dto.response.TagSearchResponse;
import com.example.history_social_backend.modules.search.dto.response.UserSearchResponse;
import com.example.history_social_backend.modules.search.service.SearchService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(ApiPaths.SEARCH)
@RequiredArgsConstructor
@Validated
public class SearchController {

    private final SearchService searchService;

    @GetMapping("/posts")
    public ApiResponse<PageResponse<PostSearchResponse>> searchPosts(
            @RequestParam("keyword") @NotBlank @Size(max = 100) String keyword,
            @PageableDefault(size = 10) Pageable pageable) {
        Page<PostSearchResponse> results = searchService.searchPosts(keyword, pageable);
        return ApiResponse.success(PageResponse.from(results));
    }

    @GetMapping("/users")
    public ApiResponse<PageResponse<UserSearchResponse>> searchUsers(
            @RequestParam("keyword") @NotBlank @Size(max = 100) String keyword,
            @PageableDefault(size = 10) Pageable pageable) {
        Page<UserSearchResponse> results = searchService.searchUsers(keyword, pageable);
        return ApiResponse.success(PageResponse.from(results));
    }

    @GetMapping("/tags")
    public ApiResponse<PageResponse<TagSearchResponse>> searchTags(
            @RequestParam("keyword") @NotBlank @Size(max = 100) String keyword,
            @PageableDefault(size = 10) Pageable pageable) {
        Page<TagSearchResponse> results = searchService.searchTags(keyword, pageable);
        return ApiResponse.success(PageResponse.from(results));
    }

    @GetMapping("/all")
    public ApiResponse<SearchAllResponse> searchAll(
            @RequestParam("keyword") @NotBlank @Size(max = 100) String keyword) {
        return ApiResponse.success(searchService.searchAll(keyword));
    }

}
