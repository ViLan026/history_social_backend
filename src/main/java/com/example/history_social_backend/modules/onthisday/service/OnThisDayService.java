
package com.example.history_social_backend.modules.onthisday.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.history_social_backend.core.exception.AppException;
import com.example.history_social_backend.common.response.PageResponse;
import com.example.history_social_backend.core.exception.ErrorCode;
import com.example.history_social_backend.core.security.SecurityUtils;
import com.example.history_social_backend.modules.onthisday.domain.OnThisDay;
import com.example.history_social_backend.modules.onthisday.dto.OnThisDayRequest;
import com.example.history_social_backend.modules.onthisday.dto.OnThisDayResponse;
import com.example.history_social_backend.modules.onthisday.mapper.OnThisDayMapper;
import com.example.history_social_backend.modules.onthisday.repository.OnThisDayRepository;
import com.example.history_social_backend.modules.post.domain.Post;
import com.example.history_social_backend.modules.post.domain.PostStatus;
import com.example.history_social_backend.modules.post.domain.PostType;
import com.example.history_social_backend.modules.post.dto.request.PostCreationRequest;
import com.example.history_social_backend.modules.post.dto.request.PostUpdateRequest;
import com.example.history_social_backend.modules.post.service.PostPersistenceService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OnThisDayService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final OnThisDayRepository repository;
    private final OnThisDayMapper mapper;
    private final PostPersistenceService postPersistenceService;

    @Transactional(readOnly = true)
    public List<OnThisDayResponse> getTodayEvents() {
        LocalDate today = LocalDate.now(APP_ZONE);

        List<OnThisDay> events = repository.findEventsByMonthAndDay(
                today.getMonthValue(),
                today.getDayOfMonth(),
                PostStatus.PUBLISHED,
                PostType.ON_THIS_DAY);

        return mapper.toResponseList(events);
    }

    @Transactional
    public OnThisDayResponse create(OnThisDayRequest request) {
        UUID adminId = SecurityUtils.getCurrentUserId();

        PostCreationRequest postRequest = new PostCreationRequest();
        postRequest.setTitle(request.getTitle());
        postRequest.setContent(request.getDescription());
        postRequest.setStatus(PostStatus.PUBLISHED);
        postRequest.setTagNames(request.getTagNames());
        postRequest.setSources(request.getSources());

        Post post = postPersistenceService.saveOnThisDayPostWithinTransaction(
                postRequest,
                List.of(),
                adminId);

        OnThisDay entity = OnThisDay.builder()
                .eventDate(request.getEventDate())
                .discussionPost(post)
                .build();

        return mapper.toResponse(repository.save(entity));
    }

    @Transactional
    public OnThisDayResponse update(UUID id, OnThisDayRequest request) {
        OnThisDay entity = repository.lockActiveById(id, PostType.ON_THIS_DAY)
                .orElseThrow(() -> new AppException(ErrorCode.ON_THIS_DAY_NOT_FOUND));

        UUID adminId = SecurityUtils.getCurrentUserId();

        PostUpdateRequest postRequest = PostUpdateRequest.builder()
                .title(request.getTitle())
                .content(request.getDescription())
                .tagNames(request.getTagNames())
                .sources(request.getSources())
                .build();

        postPersistenceService.applyOnThisDayUpdateWithinTransaction(
                entity.getDiscussionPost().getId(),
                adminId,
                postRequest,
                List.of());

        entity.setEventDate(request.getEventDate());

        return mapper.toResponse(entity);
    }

    @Transactional
    public void delete(UUID id) {
        OnThisDay entity = repository.lockActiveById(id, PostType.ON_THIS_DAY)
                .orElseThrow(() -> new AppException(ErrorCode.ON_THIS_DAY_NOT_FOUND));

        postPersistenceService.softDeleteOnThisDayPostWithinTransaction(
                entity.getDiscussionPost().getId());
    }

    @Transactional(readOnly = true)
    public PageResponse<OnThisDayResponse> getAll(Pageable pageable) {
        Page<OnThisDay> entityPage = repository.findAllActive(PostType.ON_THIS_DAY, pageable);
        return PageResponse.from(entityPage.map(mapper::toResponse));
    }
}
