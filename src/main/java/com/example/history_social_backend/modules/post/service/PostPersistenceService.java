package com.example.history_social_backend.modules.post.service;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.media.internal.UploadResult;
import com.example.history_social_backend.modules.media.service.CloudinaryService;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostMedia;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostTag;
import com.example.history_social_backend.modules.post.domain.Tag;
import com.example.history_social_backend.modules.post.dto.request.PostCreationRequest;
import com.example.history_social_backend.modules.post.dto.request.PostUpdateRequest;
import com.example.history_social_backend.modules.post.dto.response.PostResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;
import com.example.history_social_backend.modules.post.repository.PostRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PostPersistenceService {
    private final PostRepository postRepository;
    private final CloudinaryService cloudinaryService;
    private final PostMapper postMapper;
    private final PostTagService tagService;
    private final PostVersionService postVersionService;


    @Transactional
    public Post savePostWithinTransaction(PostCreationRequest request, List<UploadResult> uploadResults,
            UUID authorId) {

        // Tạo Post (chưa save)
        Post post = Post.builder()
                .title(request.getTitle())
                .content(request.getContent())
                .authorId(authorId)
                // .status(request.getStatus())
                .status(request.getStatus() != null ? request.getStatus() : PostStatus.DRAFT)
                .build();

        // media
        for (int i = 0; i < uploadResults.size(); i++) {
            UploadResult ur = uploadResults.get(i);
            PostMedia media = PostMedia.builder()
                    .mediaUrl(ur.getMediaUrl())
                    .publicId(ur.getPublicId())
                    .resourceType(ur.getResourceType())
                    .mediaType(cloudinaryService.resolveMediaType(ur.getResourceType()))
                    .displayOrder(i)
                    .build();
            post.addMedia(media);
        }

        // sources
        if (!CollectionUtils.isEmpty(request.getSources())) {
            request.getSources().stream()
                    .map(postMapper::toSourceEntity) // Chỉ 1 tham số nên dùng :: vô tư
                    .forEach(post::addSource); // Add vào Post
        }

        // Resolve Tag
        Set<Tag> tags = Collections.emptySet();
        if (!CollectionUtils.isEmpty(request.getTagNames())) {
            tags = tagService.resolveOrCreateTags(request.getTagNames());
        }

        // SAVE POST TRƯỚC (để có ID)
        Post savedPost = postRepository.save(post);

        // Tạo PostTag (KHÔNG set id thủ công)
        for (Tag tag : tags) {
            PostTag pt = PostTag.of(savedPost, tag);
            savedPost.getPostTags().add(pt);
        }

        return savedPost;
    }


    @Transactional
    public PostResponse applyUpdateWithinTransaction(
            UUID postId,
            UUID currentUserId,
            PostUpdateRequest request,
            List<UploadResult> newUploads) {

        Post post = postRepository.lockActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        post = postRepository.findDetailsById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        if (post.getStatus() == PostStatus.REJECTED) {
            throw new AppException(ErrorCode.POST_CANNOT_BE_EDITED);
        }

        postVersionService.savePostVersion(post, currentUserId);

        if (!CollectionUtils.isEmpty(request.getRemoveMediaPublicIds())) {
            post.getMediaList().removeIf(m -> request.getRemoveMediaPublicIds().contains(m.getPublicId()));
        }

        // Update thông tin bài viết
        if (request.getTitle() != null) {
            post.setTitle(request.getTitle());
        }

        if (request.getContent() != null) {
            post.setContent(request.getContent());
        }

        // Đánh lại thứ tự media
        post.getMediaList().sort(Comparator.comparingInt(PostMedia::getDisplayOrder));

        for (int i = 0; i < post.getMediaList().size(); i++) {
            post.getMediaList().get(i).setDisplayOrder(i);
        }

        // Thêm media mới
        int nextOrder = post.getMediaList().size();

        for (int i = 0; i < newUploads.size(); i++) {
            UploadResult ur = newUploads.get(i);

            PostMedia media = PostMedia.builder()
                    .mediaUrl(ur.getMediaUrl())
                    .publicId(ur.getPublicId())
                    .resourceType(ur.getResourceType())
                    .mediaType(cloudinaryService.resolveMediaType(ur.getResourceType()))
                    .displayOrder(nextOrder + i)
                    .build();

            post.addMedia(media);
        }

        // Update Tag
        if (request.getTagNames() != null) {

            post.getPostTags().clear();
            postRepository.flush();

            Set<Tag> tags = tagService.resolveOrCreateTags(request.getTagNames());

            for (Tag tag : tags) {
                PostTag pt = PostTag.of(post, tag);
                post.getPostTags().add(pt);
            }
        }

        // Update Sources
        if (request.getSources() != null) {
            post.getSources().clear();

            request.getSources().stream()
                    .map(postMapper::toSourceEntity)
                    .forEach(post::addSource);
        }

        return postMapper.toPostResponse(post);

    }

}
