package com.example.history_social_backend.modules.bookmark.service;

import com.example.history_social_backend.common.response.PageResponse;
import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.bookmark.domain.Bookmark;
import com.example.history_social_backend.modules.bookmark.dto.response.BookmarkResponse;
import com.example.history_social_backend.modules.bookmark.dto.response.BookmarkToggleResponse;
import com.example.history_social_backend.modules.bookmark.mapper.BookmarkMapper;
import com.example.history_social_backend.modules.bookmark.repository.BookmarkRepository;
import com.example.history_social_backend.modules.post.dto.response.FeedPostResponse;
import com.example.history_social_backend.modules.post.repository.PostRepository;
import com.example.history_social_backend.modules.post.service.PostQueryService;


import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class BookmarkService {

    BookmarkRepository bookmarkRepository;
    BookmarkMapper bookmarkMapper;
    PostQueryService postQueryService;
    PostRepository postRepository;

    @Transactional
    public BookmarkToggleResponse toggleBookmark(UUID postId) {

        UUID userId = SecurityUtils.getCurrentUserId();

        // check tồn tại
        if (!postQueryService.existsById(postId)) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }

        // boolean exists = bookmarkRepository.existsByUserIdAndPostId(userId, postId);
        boolean exists = isBookmarked(postId);

        if (exists) {
            int deleted = bookmarkRepository.deleteByUserIdAndPostId(userId, postId);
            if (deleted > 0) {
                postRepository.decrementBookmarkCount(postId);
            }

            return BookmarkToggleResponse.builder()
                    .action("REMOVED")
                    .bookmarked(false)
                    .message("Đã gỡ bookmark")
                    .build();
        }

        Bookmark bookmark = new Bookmark();
        bookmark.setUserId(userId);
        bookmark.setPostId(postId);

        bookmarkRepository.save(bookmark);
        postRepository.incrementBookmarkCount(postId);

        return BookmarkToggleResponse.builder()
                .action("ADDED")
                .bookmarked(true)
                .message("Đã bookmark")
                .build();
    }

    @Transactional(readOnly = true)
    public PageResponse<BookmarkResponse> getBookmarkedPosts(int page, int size) {
        UUID userId = SecurityUtils.getCurrentUserId();

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by("createdAt").descending());

        Page<Bookmark> bookmarkPage = bookmarkRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);

        Page<BookmarkResponse> responsePage = bookmarkPage.map(bookmark -> {
            BookmarkResponse response = bookmarkMapper.toResponse(bookmark);

            FeedPostResponse postResponse = postQueryService.getPostById(bookmark.getPostId());

            response.setPost(postResponse);

            return response;
        });

        return PageResponse.from(responsePage);
    }

    @Transactional(readOnly = true)
    public boolean isBookmarked(UUID postId) {
        UUID userId = SecurityUtils.getCurrentUserId();

        return bookmarkRepository.existsByUserIdAndPostId(userId, postId);
    }

    @Transactional(readOnly = true)
    public long getBookmarkCount() {
        UUID userId = SecurityUtils.getCurrentUserId();

        return bookmarkRepository.countByUserId(userId);
    }
}
