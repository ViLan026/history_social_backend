
package com.example.history_social_backend.modules.post.service;

import java.time.Instant;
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
import com.example.history_social_backend.modules.post.domain.PostType;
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
    public Post savePostWithinTransaction(
            PostCreationRequest request,
            List<UploadResult> uploadResults,
            UUID authorId) {

        return persistPost(request, uploadResults, authorId, PostType.USER, null);
    }

    @Transactional
    public Post saveOnThisDayPostWithinTransaction(
            PostCreationRequest request,
            List<UploadResult> uploadResults,
            UUID adminId) {

        return persistPost(request, uploadResults, adminId, PostType.ON_THIS_DAY, PostStatus.PUBLISHED);
    }

    private Post persistPost(
            PostCreationRequest request,
            List<UploadResult> uploadResults,
            UUID authorId,
            PostType postType,
            PostStatus forcedStatus) {

        Post post = Post.builder()
                .title(request.getTitle())
                .content(request.getContent())
                .authorId(authorId)
                .postType(postType)
                .status(forcedStatus != null
                        ? forcedStatus
                        : request.getStatus() != null ? request.getStatus() : PostStatus.DRAFT)
                .build();

        if (!CollectionUtils.isEmpty(uploadResults)) {
            for (int i = 0; i < uploadResults.size(); i++) {
                UploadResult result = uploadResults.get(i);
                PostMedia media = PostMedia.builder()
                        .mediaUrl(result.getMediaUrl())
                        .publicId(result.getPublicId())
                        .resourceType(result.getResourceType())
                        .mediaType(cloudinaryService.resolveMediaType(result.getResourceType()))
                        .displayOrder(i)
                        .build();
                post.addMedia(media);
            }
        }

        if (!CollectionUtils.isEmpty(request.getSources())) {
            request.getSources().stream()
                    .map(postMapper::toSourceEntity)
                    .forEach(post::addSource);
        }

        Set<Tag> tags = CollectionUtils.isEmpty(request.getTagNames())
                ? Collections.emptySet()
                : tagService.resolveOrCreateTags(request.getTagNames());

        Post savedPost = postRepository.save(post);

        for (Tag tag : tags) {
            savedPost.getPostTags().add(PostTag.of(savedPost, tag));
        }

        return savedPost;
    }

    @Transactional
    public PostResponse applyUpdateWithinTransaction(
            UUID postId,
            UUID currentUserId,
            PostUpdateRequest request,
            List<UploadResult> newUploads) {

        Post post = loadLockedActivePost(postId);

        if (post.getPostType() != PostType.USER) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        return applyUpdate(post, currentUserId, request, newUploads);
    }

    @Transactional
    public PostResponse applyOnThisDayUpdateWithinTransaction(
            UUID postId,
            UUID adminId,
            PostUpdateRequest request,
            List<UploadResult> newUploads) {

        Post post = loadLockedActivePost(postId);

        if (post.getPostType() != PostType.ON_THIS_DAY) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }

        return applyUpdate(post, adminId, request, newUploads);
    }

    @Transactional
    public void softDeleteOnThisDayPostWithinTransaction(UUID postId) {
        Post post = postRepository.lockActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (post.getPostType() != PostType.ON_THIS_DAY) {
            throw new AppException(ErrorCode.POST_NOT_FOUND);
        }

        post.setDeletedAt(Instant.now());
    }

    private Post loadLockedActivePost(UUID postId) {
        postRepository.lockActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        return postRepository.findActiveDetailsById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));
    }

    private PostResponse applyUpdate(
            Post post,
            UUID editorId,
            PostUpdateRequest request,
            List<UploadResult> newUploads) {

        if (post.getStatus() == PostStatus.REJECTED) {
            throw new AppException(ErrorCode.POST_CANNOT_BE_EDITED);
        }

        postVersionService.savePostVersion(post, editorId);

        if (!CollectionUtils.isEmpty(request.getRemoveMediaPublicIds())) {
            List<PostMedia> removedMedia = post.getMediaList().stream()
                    .filter(media -> request.getRemoveMediaPublicIds().contains(media.getPublicId()))
                    .toList();
            removedMedia.forEach(post::removeMedia);
        }

        if (request.getTitle() != null) {
            post.setTitle(request.getTitle());
        }

        if (request.getContent() != null) {
            post.setContent(request.getContent());
        }

        post.getMediaList().sort(Comparator.comparingInt(PostMedia::getDisplayOrder));

        for (int i = 0; i < post.getMediaList().size(); i++) {
            post.getMediaList().get(i).setDisplayOrder(i);
        }

        int nextOrder = post.getMediaList().size();

        if (!CollectionUtils.isEmpty(newUploads)) {
            for (int i = 0; i < newUploads.size(); i++) {
                UploadResult result = newUploads.get(i);
                PostMedia media = PostMedia.builder()
                        .mediaUrl(result.getMediaUrl())
                        .publicId(result.getPublicId())
                        .resourceType(result.getResourceType())
                        .mediaType(cloudinaryService.resolveMediaType(result.getResourceType()))
                        .displayOrder(nextOrder + i)
                        .build();
                post.addMedia(media);
            }
        }

        if (request.getTagNames() != null) {
            post.getPostTags().clear();
            postRepository.flush();

            Set<Tag> tags = tagService.resolveOrCreateTags(request.getTagNames());
            for (Tag tag : tags) {
                post.getPostTags().add(PostTag.of(post, tag));
            }
        }

        if (request.getSources() != null) {
            post.getSources().clear();
            request.getSources().stream()
                    .map(postMapper::toSourceEntity)
                    .forEach(post::addSource);
        }

        return postMapper.toPostResponse(post);
    }
}
