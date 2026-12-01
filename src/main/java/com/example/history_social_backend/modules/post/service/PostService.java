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
import com.example.history_social_backend.modules.post.dto.response.UpdatePostStatusResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;
import com.example.history_social_backend.modules.post.repository.PostRepository;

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
import java.util.HashMap;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class PostService {

    private final PostRepository postRepository;
    private final CloudinaryService cloudinaryService;
    private final PostMapper postMapper;
    private final PostTagService tagService;
    private final ApplicationEventPublisher eventPublisher;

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

        // 7. Update usageCount
        tagService.increaseUsageCount(tags);

        return savedPost;
    }

    private record PostUpdateResult(
            PostResponse response,
            Map<String, String> filesToDelete) {
    }

    // UPDATE
    // Flow: Upload → Transaction DB → Delete old files
    // If DB fails → Rollback newly uploaded files

    public PostResponse updatePost(UUID postId, PostUpdateRequest request, List<MultipartFile> newFiles) {

        UUID currentUserId = SecurityUtils.getCurrentUserId();
        String folderName = getPostFolderForUser(currentUserId);

        // Upload file mới trước transaction
        List<UploadResult> newUploads = uploadFilesConcurrentlyWithRollback(newFiles, folderName);

        try {
            // Cập nhật DB trong transaction
            PostUpdateResult result = self.applyUpdateWithinTransaction(
                    postId,
                    currentUserId,
                    request,
                    newUploads);

            // Chỉ xóa file cũ sau khi transaction DB thành công
            if (!result.filesToDelete().isEmpty()) {
                deleteCloudinaryFiles(result.filesToDelete());
            }

            return result.response();

        } catch (Exception e) {
            log.warn("Update DB thất bại, tiến hành dọn dẹp các file mới tải lên.");

            CompletableFuture.runAsync(
                    () -> rollbackUploadedFiles(newUploads),
                    uploadExecutor);

            throw e;
        }
    }

    @Transactional
    public PostUpdateResult applyUpdateWithinTransaction(
            UUID postId,
            UUID currentUserId,
            PostUpdateRequest request,
            List<UploadResult> newUploads) {
        Post post = postRepository.findByIdWithDetails(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        // Kiểm tra quyền sở hữu
        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        // Chuẩn bị danh sách file cũ cần xóa
        Map<String, String> filesToDelete = new HashMap<>();

        if (!CollectionUtils.isEmpty(request.getRemoveMediaPublicIds())) {
            post.getMediaList().stream()
                    .filter(m -> request.getRemoveMediaPublicIds().contains(m.getPublicId()))
                    .forEach(m -> filesToDelete.put(m.getPublicId(), m.getResourceType()));

            post.getMediaList().removeIf(
                    m -> request.getRemoveMediaPublicIds().contains(m.getPublicId()));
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

            // Lấy tag cũ trước khi xóa
            Set<Tag> oldTags = post.getPostTags().stream()
                    .map(PostTag::getTag)
                    .collect(Collectors.toSet());

            post.getPostTags().clear();
            postRepository.flush();

            tagService.decreaseUsageCount(oldTags);

            Set<Tag> tags = tagService.resolveOrCreateTags(request.getTagNames());

            for (Tag tag : tags) {
                PostTag pt = PostTag.of(post, tag);
                post.getPostTags().add(pt);
            }

            tagService.increaseUsageCount(tags);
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

        return new PostUpdateResult(response, filesToDelete);
    }

    // DELETE

    @Transactional
    public void deletePost(UUID postId, UUID currentUserId) {
        Post post = postRepository.lockActiveById(postId)
                .orElseThrow(() -> new AppException(ErrorCode.POST_NOT_FOUND));

        if (!post.getAuthorId().equals(currentUserId)) {
            throw new AppException(ErrorCode.POST_FORBIDDEN);
        }

        post.setDeletedAt(java.time.Instant.now());
        postRepository.save(post);

        // eventPublisher.publishEvent(new PostDeletedEvent(this, postId,
        // currentUserId));
        log.info("Post deleted: postId={}, by={}", postId, currentUserId);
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

    // Chỉ xóa file trên Cloudinary, KHÔNG touch entity
    // Nhận Map<PublicId, ResourceType> và dùng Batch Delete
    private void deleteCloudinaryFiles(Map<String, String> filesToDelete) {
        if (CollectionUtils.isEmpty(filesToDelete))
            return;

        CompletableFuture.runAsync(() -> {
            Map<String, List<String>> groupedByType = filesToDelete.entrySet().stream()
                    .collect(Collectors.groupingBy(
                            Map.Entry::getValue,
                            Collectors.mapping(Map.Entry::getKey, Collectors.toList())));

            groupedByType.forEach((type, ids) -> {
                try {
                    cloudinaryService.deleteFiles(ids, type);
                    log.debug("Batch deleted Cloudinary files type {}: {}", type, ids);
                } catch (Exception e) {
                    log.warn("Failed to batch delete type {}: {}", type, e.getMessage());
                }
            });
        }, uploadExecutor);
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
