
package com.example.history_social_backend.modules.search.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.modules.search.dto.response.PostSearchResponse;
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

    private final PostSearchRepository postSearchRepository;
    private final PostSearchMapper postSearchMapper;

    private final UserSearchRepository userSearchRepository;
    private final UserSearchMapper userSearchMapper;
    private final TagSearchRepository tagSearchRepository;
    private final TagSearchMapper tagSearchMapper;

    @Transactional(readOnly = true)
    public Page<PostSearchResponse> searchPosts(String keyword, Pageable pageable) {
        String normalizedKeyword = keyword.trim();
        int pageSize = Math.min(pageable.getPageSize(), MAX_PAGE_SIZE);

        Pageable searchPageable = PageRequest.of(
                pageable.getPageNumber(),
                pageSize);

        return postSearchRepository.searchPublishedPosts(normalizedKeyword, searchPageable)
                .map(postSearchMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<UserSearchResponse> searchUsers(String keyword, Pageable pageable) {
        String normalizedKeyword = keyword.trim();
        Pageable pageRequest = PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        return userSearchRepository.searchActiveUsers(normalizedKeyword, pageRequest).map(userSearchMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<TagSearchResponse> searchTags(String keyword, Pageable pageable) {
        String normalizedKeyword = keyword.trim();
        Pageable pageRequest = PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        return tagSearchRepository.searchVisibleTags(normalizedKeyword, pageRequest).map(tagSearchMapper::toResponse);
    }

}
