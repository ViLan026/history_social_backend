CREATE TABLE users (
    id UUID PRIMARY KEY,

    email VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,

    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,
    deleted_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'DEACTIVATED', 'SUSPENDED'))
);

CREATE UNIQUE INDEX uq_users_email_active
    ON users (LOWER(email))
    WHERE deleted_at IS NULL;


CREATE TABLE profiles (
    user_id UUID PRIMARY KEY,

    username VARCHAR(100) NOT NULL,
    display_name VARCHAR(100),
    avatar_url VARCHAR(1000),
    bio TEXT,

    follower_count BIGINT NOT NULL DEFAULT 0,
    following_count BIGINT NOT NULL DEFAULT 0,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT uq_profiles_username UNIQUE (username),

	CONSTRAINT chk_profiles_follower_count CHECK (follower_count >= 0),
    CONSTRAINT chk_profiles_following_count CHECK (following_count >= 0),

	CONSTRAINT fk_profiles_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);



CREATE TABLE roles (
    id UUID PRIMARY KEY,

    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL
);


CREATE TABLE app_permissions (
    id UUID PRIMARY KEY,

    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL
);



CREATE TABLE user_roles (
	user_id uuid NOT NULL,
	role_id uuid NOT NULL,

	CONSTRAINT user_roles_pkey PRIMARY KEY (user_id, role_id),
	
	CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE,
	CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);


CREATE TABLE role_permissions (
	role_id uuid NOT NULL,
	permission_id uuid NOT NULL,
	CONSTRAINT role_permissions_pkey PRIMARY KEY (role_id, permission_id),
	CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_id) REFERENCES app_permissions(id) ON DELETE CASCADE,
	CONSTRAINT fk_role_permissions_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);


CREATE TABLE refresh_token (
    id VARCHAR(255) PRIMARY KEY,

    user_id UUID NOT NULL,

    expiry_time TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT fk_refresh_token_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);



CREATE TABLE posts (
    id UUID PRIMARY KEY,

    author_id UUID NOT NULL,

    title VARCHAR(500) NOT NULL,
    content TEXT NOT NULL,

    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    post_type VARCHAR(30) NOT NULL DEFAULT 'USER',

    reaction_count BIGINT NOT NULL DEFAULT 0,
    comment_count BIGINT NOT NULL DEFAULT 0,
    bookmark_count BIGINT NOT NULL DEFAULT 0,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,
    deleted_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_posts_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'HIDDEN', 'REJECTED')
    ),
    CONSTRAINT chk_posts_type CHECK (
        post_type IN ('USER', 'ON_THIS_DAY')
    ),

    CONSTRAINT chk_posts_reaction_count CHECK (reaction_count >= 0),
    CONSTRAINT chk_posts_comment_count CHECK (comment_count >= 0),
    CONSTRAINT chk_posts_bookmark_count CHECK (bookmark_count >= 0),

    CONSTRAINT fk_posts_author FOREIGN KEY (author_id) REFERENCES users(id) ON DELETE RESTRICT
);


	
CREATE TABLE tags (
    id UUID PRIMARY KEY,

    name VARCHAR(100) NOT NULL UNIQUE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL
);



CREATE TABLE post_media (
    id UUID PRIMARY KEY,

    post_id UUID NOT NULL,

    media_type VARCHAR(20) NOT NULL,
    resource_type VARCHAR(20) NOT NULL,

    public_id VARCHAR(500) NOT NULL,
    media_url VARCHAR(1000) NOT NULL,

    display_order INTEGER NOT NULL DEFAULT 0,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_post_media_type
        CHECK (
            media_type IN ('IMAGE', 'VIDEO', 'DOCUMENT')
        ),

    CONSTRAINT chk_post_media_display_order CHECK (display_order >= 0),

	CONSTRAINT fk_post_media_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE
);



CREATE TABLE post_sources (
    id UUID PRIMARY KEY,

    post_id UUID NOT NULL,

    title VARCHAR(500) NOT NULL,
    author_name VARCHAR(300),
    published_year INTEGER,
    url VARCHAR(1000),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_post_sources_year
        CHECK (
            published_year IS NULL
            OR published_year BETWEEN 1 AND 9999
        ),

	CONSTRAINT fk_post_sources_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE
);



CREATE TABLE post_tags (
    post_id UUID NOT NULL,
    tag_id UUID NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

	CONSTRAINT post_tags_pkey PRIMARY KEY (post_id, tag_id),
	CONSTRAINT fk_post_tags_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE,
	CONSTRAINT fk_post_tags_tag FOREIGN KEY (tag_id) REFERENCES tags(id) ON DELETE CASCADE
);



CREATE TABLE comments (
    id UUID PRIMARY KEY,

    post_id UUID NOT NULL,
    author_id UUID NOT NULL,
    parent_id UUID,

    content VARCHAR(5000) NOT NULL,

    status VARCHAR(30) NOT NULL DEFAULT 'VISIBLE',

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,
    deleted_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_comments_status CHECK (status IN ('VISIBLE', 'HIDDEN')),

    -- Phục vụ khóa ngoại composite cho parent comment
    CONSTRAINT uq_comments_id_post UNIQUE (id, post_id),

    CONSTRAINT fk_comments_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE,

    CONSTRAINT fk_comments_author FOREIGN KEY (author_id) REFERENCES users(id) ON DELETE RESTRICT,

    -- Đảm bảo comment cha thuộc cùng bài viết
    CONSTRAINT fk_comments_parent FOREIGN KEY (parent_id, post_id) REFERENCES comments(id, post_id) ON DELETE CASCADE,

    CONSTRAINT chk_comments_content_length
        CHECK (char_length(trim(content)) BETWEEN 1 AND 5000)
);




CREATE TABLE reactions (
    id UUID PRIMARY KEY,

    post_id UUID NOT NULL,
    user_id UUID NOT NULL,

    type VARCHAR(30) NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_reactions_type
        CHECK (
            type IN (
                'INFORMATIVE',
                'SURPRISED',
                'SAD',
                'LIKE',
                'LOVE',
                'ANGRY'
            )
        ),
	CONSTRAINT reactions_post_id_user_id_key UNIQUE (post_id, user_id),

    CONSTRAINT fk_reactions_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE,
    CONSTRAINT fk_reactions_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);



CREATE TABLE bookmarks (
    id UUID PRIMARY KEY,

    post_id UUID NOT NULL,
    user_id UUID NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

	CONSTRAINT bookmarks_post_id_user_id_key UNIQUE (post_id, user_id),
    CONSTRAINT fk_bookmarks_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE, 
    CONSTRAINT fk_bookmarks_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE

);




CREATE TABLE follows (
    id UUID PRIMARY KEY,

    follower_id UUID NOT NULL,
    following_id UUID NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

	CONSTRAINT follows_follower_id_following_id_key UNIQUE (follower_id, following_id),
	CONSTRAINT chk_follow_self CHECK (follower_id <> following_id),
    CONSTRAINT fk_follows_follower FOREIGN KEY (follower_id)  REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_follows_following FOREIGN KEY (following_id) REFERENCES users(id) ON DELETE CASCADE
);




CREATE TABLE notifications (
	id UUID PRIMARY KEY,

    recipient_id UUID NOT NULL,
    actor_id UUID,

    reference_id UUID,

    type VARCHAR(30) NOT NULL,
    content TEXT,

    is_read BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_notifications_type
        CHECK (
            type IN (
                'REACTION',
                'COMMENT',
                'REPLY',
                'FOLLOW',
                'SYSTEM',
                'POST',
                'REPORT'
            )
        ),

    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id) REFERENCES users(id) ON DELETE CASCADE, 
    CONSTRAINT fk_notifications_actor FOREIGN KEY (actor_id) REFERENCES users(id) ON DELETE SET NULL
);





CREATE TABLE reports (
	id UUID PRIMARY KEY,

    reporter_id UUID NOT NULL,

    target_type VARCHAR(30) NOT NULL,
    target_id UUID NOT NULL,

    reason_type VARCHAR(50) NOT NULL,
    reason_text TEXT,

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

    reviewed_by UUID,
    admin_note TEXT,
    reviewed_at TIMESTAMPTZ NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_reports_reason_type
        CHECK (
            reason_type IN (
                'MISINFORMATION',
                'FAKE_HISTORY',
                'HATE_SPEECH',
                'VIOLENCE',
                'HARASSMENT',
                'SPAM',
                'INAPPROPRIATE',
                'OTHER'
            )
        ),

    CONSTRAINT chk_reports_target_type CHECK (target_type IN ('USER', 'POST', 'COMMENT')),

    CONSTRAINT chk_reports_status CHECK ( status IN ('PENDING', 'RESOLVED', 'DISMISSED')),

    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users(id) ON DELETE RESTRICT, 
    CONSTRAINT fk_reports_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL
);




CREATE TABLE on_this_day (
    id UUID PRIMARY KEY,
    event_date DATE NOT NULL,
    discussion_post_id UUID NOT NULL,

    CONSTRAINT uq_on_this_day_discussion_post UNIQUE (discussion_post_id),
    CONSTRAINT fk_on_this_day_discussion_post FOREIGN KEY (discussion_post_id) REFERENCES posts(id)
);


CREATE TABLE post_versions (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL,
    version_number INTEGER NOT NULL,
    editor_id UUID,
    title VARCHAR(500) NOT NULL,
    content TEXT NOT NULL,
    media_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    sources_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    tags_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_post_versions_post_version UNIQUE (post_id, version_number),
    CONSTRAINT chk_post_versions_version_number CHECK (version_number > 0),
    CONSTRAINT fk_post_versions_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE,
    CONSTRAINT fk_post_versions_editor FOREIGN KEY (editor_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_post_versions_post_created ON post_versions (post_id, created_at DESC);




CREATE TABLE moderation_history (
    id UUID PRIMARY KEY,

    target_type VARCHAR(20) NOT NULL,
    target_id UUID NOT NULL,

    old_status VARCHAR(30) NOT NULL,
    new_status VARCHAR(30) NOT NULL,

    changed_by UUID NOT NULL,
    reason TEXT NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NULL,

    CONSTRAINT chk_moderation_status_values
        CHECK (
            (
                target_type = 'USER'
                AND old_status IN ('ACTIVE', 'DEACTIVATED', 'SUSPENDED')
                AND new_status IN ('ACTIVE', 'DEACTIVATED', 'SUSPENDED')
            )
            OR
            (
                target_type = 'POST'
                AND old_status IN ('DRAFT', 'PUBLISHED', 'HIDDEN', 'REJECTED')
                AND new_status IN ('DRAFT', 'PUBLISHED', 'HIDDEN', 'REJECTED')
            )
            OR
            (
                target_type = 'COMMENT'
                AND old_status IN ('VISIBLE', 'HIDDEN')
                AND new_status IN ('VISIBLE', 'HIDDEN')
            )
        ),

    CONSTRAINT chk_moderation_target_type CHECK (target_type IN ('USER', 'POST', 'COMMENT')),
    CONSTRAINT chk_moderation_status_change CHECK (old_status <> new_status),
    CONSTRAINT chk_moderation_reason CHECK (LENGTH(TRIM(reason)) > 0),
    CONSTRAINT fk_moderation_changed_by FOREIGN KEY (changed_by) REFERENCES users(id) ON DELETE RESTRICT
);

CREATE INDEX idx_moderation_history_target ON moderation_history (target_type, target_id, created_at DESC);
CREATE INDEX idx_moderation_history_changed_by ON moderation_history (changed_by, created_at DESC);



CREATE INDEX idx_user_roles_role_id ON user_roles(role_id);
CREATE INDEX idx_role_permissions_permission_id ON role_permissions(permission_id);


CREATE INDEX idx_posts_author_created ON posts (author_id, created_at DESC);
CREATE INDEX idx_posts_status_created ON posts (status, created_at DESC);
CREATE INDEX idx_post_media_post_order ON post_media (post_id, display_order);
CREATE INDEX idx_post_sources_post ON post_sources (post_id);

CREATE INDEX idx_posts_type_status_created ON posts (post_type, status, created_at DESC);
CREATE INDEX idx_on_this_day_month_day ON on_this_day (
    (EXTRACT(MONTH FROM event_date)),
    (EXTRACT(DAY FROM event_date))
);


CREATE INDEX idx_comments_parent ON comments (parent_id);
CREATE INDEX idx_comments_visible_post_created
    ON comments (post_id, created_at DESC)
    WHERE deleted_at IS NULL AND status = 'VISIBLE';

CREATE INDEX idx_reactions_post ON reactions (post_id);
CREATE INDEX idx_bookmarks_user_created ON bookmarks (user_id, created_at DESC);
CREATE INDEX idx_follows_following ON follows (following_id);



CREATE INDEX idx_notifications_recipient_created ON notifications (recipient_id, created_at DESC);

CREATE INDEX idx_reports_target ON reports (target_type, target_id);

CREATE INDEX idx_reports_status_created ON reports (status, created_at DESC);



CREATE INDEX idx_refresh_token_user ON refresh_token (user_id);



