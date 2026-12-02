package com.example.history_social_backend.modules.post.service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.modules.post.domain.MediaType;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostMedia;
import com.example.history_social_backend.modules.post.domain.PostSource;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostTag;
import com.example.history_social_backend.modules.post.domain.PostVersion;
import com.example.history_social_backend.modules.post.dto.response.PostResponse;
import com.example.history_social_backend.modules.post.dto.response.PostVersionResponse;
import com.example.history_social_backend.modules.post.mapper.PostMapper;
import com.example.history_social_backend.modules.post.repository.PostRepository;
import com.example.history_social_backend.modules.post.repository.PostVersionRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;


import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

import com.example.history_social_backend.modules.post.domain.Tag;


@Service
@RequiredArgsConstructor
public class PostVersionService {

    private final PostVersionRepository postVersionRepository;
    private final ObjectMapper objectMapper;
    private final PostRepository postRepository;
    private final PostTagService tagService;
    private final PostMapper postMapper;
    
    
    private record MediaSnapshot(UUID id, String mediaUrl, String publicId, String mediaType, String resourceType,
            Integer displayOrder) {
    }

    private record SourceSnapshot(String title, String url, String authorName, Integer publishedYear) {
    }

    private record TagSnapshot(String name) {
    }

    // Khóa bài viết đang hoạt động.
    // Lấy đầy đủ media, sources, tags.
    // Kiểm tra người chỉnh sửa có phải tác giả không.
    // Kiểm tra bài viết có bị REJECTED không.
    // Lưu snapshot phiên bản hiện tại.
    // Thực hiện cập nhật title, content, media, tags và sources.

    protected void savePostVersion(Post post, UUID editorId) {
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
                .map(t -> new TagSnapshot(t.getName()))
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

}
