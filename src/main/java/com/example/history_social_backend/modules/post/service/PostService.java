package com.example.history_social_backend.modules.post.service;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.media.internal.UploadResult;
import com.example.history_social_backend.modules.media.service.CloudinaryService;
import com.example.history_social_backend.modules.post.domain.*;
import com.example.history_social_backend.modules.post.dto.request.PostCreationRequest;
import com.example.history_social_backend.modules.post.dto.request.PostUpdateRequest;
import com.example.history_social_backend.modules.post.dto.response.PostResponse;
import com.example.history_social_backend.modules.post.dto.response.PostVersionResponse;
import com.example.history_social_backend.modules.post.dto.response.UpdatePostStatusResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;
import com.example.history_social_backend.modules.post.repository.PostRepository;
import com.example.history_social_backend.modules.post.repository.PostVersionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PreDestroy;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import com.example.history_social_backend.modules.notification.event.PostStatusChangedEvent;
import org.springframework.context.ApplicationEventPublisher;

import com.fasterxml.jackson.databind.ObjectMapper;


import com.fasterxml.jackson.core.type.TypeReference;


@Service
@RequiredArgsConstructor
@Slf4j
public class PostService {

    private final PostRepository postRepository;
    private final CloudinaryService cloudinaryService;
    private final PostMapper postMapper;
    private final PostTagService tagService;
    private final ApplicationEventPublisher eventPublisher;

    private final PostVersionRepository postVersionRepository;
    private final ObjectMapper objectMapper;

    // Thread pool riêng cho upload (max 10 concurrent uploads)
    private final ExecutorService uploadExecutor = Executors.newFixedThreadPool(10);

    @Autowired
    @Lazy
    private PostService self;

    // CREATE
    // flow: Upload file → Validate → Resolve Tag → Create Post → Attach relations →
    // Save → Publish event

    public PostResponse createPost(PostCreationRequest request, List<MultipartFile> files) {
        log.info("CREATE POST request status = {}", request.getStatus());

        UUID authorId = SecurityUtils.getCurrentUserId();

        if (request.getStatus() != PostStatus.DRAFT && request.getStatus() != PostStatus.PUBLISHED) {
            throw new AppException(ErrorCode.INVALID_POST_STATUS);
        }

        // Service tự quyết định folder structure
        String folderName = getPostFolderForUser(authorId);

        // 1. Upload files đa luồng lên Cloudinary
        List<UploadResult> uploadResults = uploadFilesConcurrentlyWithRollback(files, folderName);

        Post savedPost;
        try {
            // 2. Lưu DB qua 'self' để giữ được @Transactional
            savedPost = self.savePostWithinTransaction(request, uploadResults, authorId);

        } catch (Exception e) {
            // 4. Rollback file trên Cloudinary không đồng bộ (non-blocking)
            log.warn("Lưu DB thất bại, tiến hành xóa bù trừ {} file đã upload", uploadResults.size());
            CompletableFuture.runAsync(() -> rollbackUploadedFiles(uploadResults), uploadExecutor);
            throw e;
        }

        eventPublisher.publishEvent(
                PostStatusChangedEvent.builder()
                        .postId(savedPost.getId())
                        .recipientId(savedPost.getAuthorId())
                        .status(savedPost.getStatus())
                        .reason("Bài viết đã được hệ thống cập nhật trạng thái")
                        .build());

        return postMapper.toPostResponse(savedPost);
    }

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

    private record PostUpdateResult(PostResponse response) {
    }

    private record MediaSnapshot(UUID id, String mediaUrl, String publicId, String mediaType, String resourceType,
            Integer displayOrder) {
    }

    private record SourceSnapshot(String title, String url, String authorName, Integer publishedYear) {
    }

    private record TagSnapshot(String name, String description) {
    }

    // Khóa bài viết đang hoạt động.
    // Lấy đầy đủ media, sources, tags.
    // Kiểm tra người chỉnh sửa có phải tác giả không.
    // Kiểm tra bài viết có bị REJECTED không.
    // Lưu snapshot phiên bản hiện tại.
    // Thực hiện cập nhật title, content, media, tags và sources.

    private void savePostVersion(Post post, UUID editorId) {
        int nextVersion = postVersionRepository.findTopByPostIdOrderByVersionNumberDesc(post.getId())
                .map(version -> version.getVersionNumber() + 1)
                .orElse(1);

        List<MediaSnapshot> media = post.getMediaList().stream()
                .sorted(Comparator.comparing(PostMedia::getDisplayOrder))
                .map(m -> new MediaSnapshot(m.getId(), m.getMediaUrl(), m.getPublicId(), m.getMediaType().name(),
                        m.getResourceType(), m.getDisplayOrder()))
                .toList();

        List<SourceSnapshot> sources = post.getSources().stream()
                .map(s -> new SourceSnapshot(s.getTitle(), s.getUrl(), s.getAuthorName(), s.getPublishedYear()))
                .toList();

        List<TagSnapshot> tags = post.getPostTags().stream()
                .map(PostTag::getTag)
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(Tag::getName))
                .map(t -> new TagSnapshot(t.getName(), t.getDescription()))
                .toList();

        PostVersion version = PostVersion.builder()
                .postId(post.getId())
                .versionNumber(nextVersion)
                .editorId(editorId)
                .title(post.getTitle())
                .content(post.getContent())
                .mediaSnapshot(objectMapper.valueToTree(media))
                .sourcesSnapshot(objectMapper.valueToTree(sources))
                .tagsSnapshot(objectMapper.valueToTree(tags))
                .build();

        postVersionRepository.save(version);
    }

    @Transactional(readOnly = true)
    public List<PostVersionResponse> getPostVersions(UUID postId, UUID currentUserId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        return postVersionRepository.findAllByPostIdOrderByVersionNumberDesc(postId).stream()
                .map(v -> PostVersionResponse.builder()
                        .id(v.getId())
                        .postId(v.getPostId())
                        .versionNumber(v.getVersionNumber())
                        .editorId(v.getEditorId())
                        .title(v.getTitle())
                        .content(v.getContent())
                        .mediaSnapshot(v.getMediaSnapshot())
                        .sourcesSnapshot(v.getSourcesSnapshot())
                        .tagsSnapshot(v.getTagsSnapshot())
                        .createdAt(v.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional
    public PostResponse restorePostVersion(UUID postId, Integer versionNumber, UUID currentUserId) {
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

        PostVersion version = postVersionRepository.findByPostIdAndVersionNumber(postId, versionNumber)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        savePostVersion(post, currentUserId);

        List<MediaSnapshot> mediaSnapshots = objectMapper.convertValue(version.getMediaSnapshot(),
                new TypeReference<List<MediaSnapshot>>() {
                });
        List<SourceSnapshot> sourceSnapshots = objectMapper.convertValue(version.getSourcesSnapshot(),
                new TypeReference<List<SourceSnapshot>>() {
                });
        List<TagSnapshot> tagSnapshots = objectMapper.convertValue(version.getTagsSnapshot(),
                new TypeReference<List<TagSnapshot>>() {
                });

        post.getMediaList().clear();
        post.getSources().clear();
        post.getPostTags().clear();
        postRepository.flush();

        post.setTitle(version.getTitle());
        post.setContent(version.getContent());

        for (MediaSnapshot snapshot : mediaSnapshots) {
            PostMedia media = PostMedia.builder()
                    .mediaUrl(snapshot.mediaUrl())
                    .publicId(snapshot.publicId())
                    .mediaType(MediaType.valueOf(snapshot.mediaType()))
                    .resourceType(snapshot.resourceType())
                    .displayOrder(snapshot.displayOrder())
                    .build();
            post.addMedia(media);
        }

        for (SourceSnapshot snapshot : sourceSnapshots) {
            PostSource source = PostSource.builder()
                    .title(snapshot.title())
                    .url(snapshot.url())
                    .authorName(snapshot.authorName())
                    .publishedYear(snapshot.publishedYear())
                    .build();
            post.addSource(source);
        }

        Set<String> tagNames = tagSnapshots.stream()
                .map(TagSnapshot::name)
                .collect(Collectors.toSet());

        if (!tagNames.isEmpty()) {
            Set<Tag> tags = tagService.resolveOrCreateTags(tagNames);
            for (Tag tag : tags) {
                post.getPostTags().add(PostTag.of(post, tag));
            }
        }

        return postMapper.toPostResponse(post);
    }

    // UPDATE
    // Flow: Upload → Transaction DB
    // If DB fails → Rollback newly uploaded files

    public PostResponse updatePost(UUID postId, PostUpdateRequest request, List<MultipartFile> newFiles) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        String folderName = getPostFolderForUser(currentUserId);
        List<UploadResult> newUploads = uploadFilesConcurrentlyWithRollback(newFiles, folderName);

        try {
            PostUpdateResult result = self.applyUpdateWithinTransaction(postId, currentUserId, request, newUploads);
            return result.response();
        } catch (Exception e) {
            log.warn("Update DB thất bại, tiến hành dọn dẹp các file mới tải lên.");
            CompletableFuture.runAsync(() -> rollbackUploadedFiles(newUploads), uploadExecutor);
            throw e;
        }
    }

    @Transactional
    public PostUpdateResult applyUpdateWithinTransaction(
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

        // Map response ngay trong transaction
        PostResponse response = postMapper.toPostResponse(post);

        return new PostUpdateResult(response);

    }

    @Transactional
    public void deletePost(UUID postId, UUID currentUserId) {
        Post post = postRepository.lockActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        post.setDeletedAt(java.time.Instant.now());
        postRepository.save(post);

        // log.info("Post deleted: postId={}, by={}", postId, currentUserId);
    }

    @Transactional
    public void restorePost(UUID postId, UUID currentUserId) {
        Post post = postRepository.findPostIncludingDeleted(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        // Idempotent: restoring an active post leaves it unchanged.
        if (post.getDeletedAt() != null) {
            post.setDeletedAt(null);
            postRepository.save(post);
        }

        log.info("Post restored: postId={}, by={}", postId, currentUserId);
    }

    // PRIVATE HELPERS

    private List<UploadResult> uploadFilesConcurrentlyWithRollback(List<MultipartFile> files, String folderName) {
        if (CollectionUtils.isEmpty(files)) {
            log.warn("Không có file  mới nào được tải lên");

            return List.of();
        }

        List<CompletableFuture<UploadResult>> futures = files.stream()
                .map(file -> CompletableFuture.supplyAsync(
                        () -> cloudinaryService.uploadFile(file, folderName),
                        uploadExecutor // Dùng thread pool riêng
                ))
                .toList();

        log.warn("thêm một file mới");

        try {
            return futures.stream().map(CompletableFuture::join).collect(Collectors.toList());
        } catch (Exception e) {
            List<UploadResult> successfulUploads = futures.stream()
                    .filter(f -> f.isDone() && !f.isCompletedExceptionally())
                    .map(CompletableFuture::join)
                    .toList();

            log.error("Một số file tải lên bị lỗi. Thực hiện rollback {} file đã tải lên trước đó.",
                    successfulUploads.size());
            rollbackUploadedFiles(successfulUploads);

            throw new AppException(ErrorCode.UPLOAD_FAILED);
        }
    }

    // Dùng Batch Delete thay vì vòng lặp For
    private void rollbackUploadedFiles(List<UploadResult> uploadedFiles) {
        if (CollectionUtils.isEmpty(uploadedFiles))
            return;

        Map<String, List<String>> groupedByType = uploadedFiles.stream()
                .collect(Collectors.groupingBy(
                        UploadResult::getResourceType,
                        Collectors.mapping(UploadResult::getPublicId, Collectors.toList())));

        groupedByType.forEach((type, ids) -> {
            try {
                cloudinaryService.deleteFiles(ids, type);
            } catch (Exception ce) {
                log.error("CRITICAL: rollback batch delete failed for type {}: {}", type, ce.getMessage());
            }
        });
    }

    @PreDestroy
    public void cleanup() {
        uploadExecutor.shutdown();
        log.info("Upload executor shutdown");
    }

    private String getPostFolderForUser(UUID userId) {
        return "history_social/" + "posts/" + userId.toString();
    }

    @Transactional
    public UpdatePostStatusResponse updateMyPostStatus(
            UUID postId,
            PostStatus newStatus) {

        UUID currentUserId = SecurityUtils.getCurrentUserId();

        Post post = postRepository.findActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.FORBIDDEN);
        }

        PostStatus currentStatus = post.getStatus();

        if (!isValidUserStatusTransition(currentStatus, newStatus)) {
            throw new AppException(ErrorCode.INVALID_POST_STATUS_TRANSITION);
        }

        post.setStatus(newStatus);

        Post savedPost = postRepository.save(post);

        return UpdatePostStatusResponse.builder()
                .postId(savedPost.getId())
                .status(savedPost.getStatus())
                .build();
    }

    private boolean isValidUserStatusTransition(
            PostStatus currentStatus,
            PostStatus newStatus) {

        return switch (currentStatus) {

            case DRAFT ->
                newStatus == PostStatus.PUBLISHED;

            case PUBLISHED ->
                newStatus == PostStatus.HIDDEN;

            case HIDDEN ->
                newStatus == PostStatus.PUBLISHED;

            default -> false;
        };
    }
}
