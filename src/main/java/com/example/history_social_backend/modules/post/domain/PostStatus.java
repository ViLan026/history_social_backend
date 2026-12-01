package com.example.history_social_backend.modules.post.domain;

public enum PostStatus {
    DRAFT,        // Nháp
    PUBLISHED,    // người dùng đăng bài 
    HIDDEN,        // người dùng ẩn bài viết
    REJECTED,    // admin check thấy vi phạm
}
 