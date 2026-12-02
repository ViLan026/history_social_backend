
package com.example.history_social_backend.modules.search.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.modules.search.dto.response.PostSearchResponse;
import com.example.history_social_backend.modules.search.dto.response.SearchAllResponse;
import com.example.history_social_backend.modules.search.dto.response.TagSearchResponse;
import com.example.history_social_backend.modules.search.dto.response.UserSearchResponse;
import com.example.history_social_backend.modules.search.mapper.PostSearchMapper;
import com.example.history_social_backend.modules.search.mapper.TagSearchMapper;
import com.example.history_social_backend.modules.search.mapper.UserSearchMapper;
import com.example.history_social_backend.modules.search.repository.PostSearchRepository;
import com.example.history_social_backend.modules.search.repository.TagSearchRepository;
import com.example.history_social_backend.modules.search.repository.UserSearchRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SearchService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int ALL_SEARCH_LIMIT = 5;
    private static final int MAX_KEYWORD_LENGTH = 100;

    private final PostSearchRepository postSearchRepository;
    private final PostSearchMapper postSearchMapper;
    private final UserSearchRepository userSearchRepository;
    private final UserSearchMapper userSearchMapper;
    private final TagSearchRepository tagSearchRepository;
    private final TagSearchMapper tagSearchMapper;

    @Transactional(readOnly = true)
    public Page<PostSearchResponse> searchPosts(String keyword, Pageable pageable) {
        String normalizedKeyword = normalizeKeyword(keyword);
        Pageable searchPageable = createSearchPageable(pageable);

        return postSearchRepository.searchPublishedPosts(normalizedKeyword, searchPageable)
                .map(postSearchMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<UserSearchResponse> searchUsers(String keyword, Pageable pageable) {
        String normalizedKeyword = normalizeKeyword(keyword);
        Pageable searchPageable = createSearchPageable(pageable);

        return userSearchRepository.searchActiveUsers(normalizedKeyword, searchPageable)
                .map(userSearchMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<TagSearchResponse> searchTags(String keyword, Pageable pageable) {
        String normalizedKeyword = normalizeKeyword(keyword);
        Pageable searchPageable = createSearchPageable(pageable);

        return tagSearchRepository.searchVisibleTags(normalizedKeyword, searchPageable)
                .map(tagSearchMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public SearchAllResponse searchAll(String keyword) {
        String normalizedKeyword = normalizeKeyword(keyword);
        Pageable pageable = PageRequest.of(0, ALL_SEARCH_LIMIT);

        return SearchAllResponse.builder()
                .posts(postSearchRepository.searchPublishedPosts(normalizedKeyword, pageable)
                        .map(postSearchMapper::toResponse).getContent())
                .users(userSearchRepository.searchActiveUsers(normalizedKeyword, pageable)
                        .map(userSearchMapper::toResponse).getContent())
                .tags(tagSearchRepository.searchVisibleTags(normalizedKeyword, pageable)
                        .map(tagSearchMapper::toResponse).getContent())
                .build();
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException("Keyword must not be blank");
        }

        String normalized = keyword.trim();

        if (normalized.length() > MAX_KEYWORD_LENGTH) {
            throw new IllegalArgumentException("Keyword must not exceed 100 characters");
        }

        return normalized
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    private Pageable createSearchPageable(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            throw new IllegalArgumentException("Thông tin phân trang không hợp lệ");
        }

        int pageSize = Math.max(1, Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        return PageRequest.of(pageable.getPageNumber(), pageSize);
    }
}
