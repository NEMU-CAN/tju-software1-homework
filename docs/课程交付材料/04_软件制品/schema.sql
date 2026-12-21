-- 寻物记 · 校园失物招领平台 数据库初始化脚本 (MySQL 8.0+)
-- 对应文档：docs/前置设计/数据模型与业务规则.md

CREATE TABLE IF NOT EXISTS users (
    id CHAR(36) PRIMARY KEY,
    account VARCHAR(32) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(30) NOT NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'USER',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    avatar_url VARCHAR(500) NULL,
    last_login_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_users_created_at (created_at)
);

CREATE TABLE IF NOT EXISTS categories (
    id CHAR(36) PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(20) NOT NULL UNIQUE,
    icon VARCHAR(64) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS items (
    id CHAR(36) PRIMARY KEY,
    owner_id CHAR(36) NOT NULL,
    item_type VARCHAR(8) NOT NULL,
    category_id CHAR(36) NOT NULL,
    title VARCHAR(80) NOT NULL,
    public_description VARCHAR(1000) NOT NULL,
    private_hints VARCHAR(500) NULL,
    occurred_start_at TIMESTAMP NOT NULL,
    occurred_end_at TIMESTAMP NOT NULL,
    location_text VARCHAR(120) NOT NULL,
    location_code VARCHAR(32) NULL,
    contact_policy VARCHAR(32) NOT NULL DEFAULT 'PLATFORM_ONLY',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
    visibility_status VARCHAR(16) NOT NULL DEFAULT 'PUBLIC',
    review_note VARCHAR(300) NULL,
    reviewed_by CHAR(36) NULL,
    reviewed_at TIMESTAMP NULL,
    closed_reason VARCHAR(300) NULL,
    version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_items_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT fk_items_category FOREIGN KEY (category_id) REFERENCES categories (id),
    INDEX idx_items_public_list (visibility_status, status, created_at DESC),
    INDEX idx_items_filter (item_type, category_id, occurred_start_at),
    INDEX idx_items_owner (owner_id, created_at DESC)
);

CREATE TABLE IF NOT EXISTS item_images (
    id CHAR(36) PRIMARY KEY,
    item_id CHAR(36) NOT NULL,
    url VARCHAR(500) NOT NULL,
    thumbnail_url VARCHAR(500) NULL,
    content_type VARCHAR(40) NOT NULL,
    size_bytes INT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_item_images_item FOREIGN KEY (item_id) REFERENCES items (id)
);

CREATE TABLE IF NOT EXISTS claims (
    id CHAR(36) PRIMARY KEY,
    item_id CHAR(36) NOT NULL,
    applicant_id CHAR(36) NOT NULL,
    proof_note VARCHAR(800) NOT NULL,
    supplement_note VARCHAR(800) NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    handler_id CHAR(36) NULL,
    decision_note VARCHAR(500) NULL,
    handled_at TIMESTAMP NULL,
    version INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_claims_item FOREIGN KEY (item_id) REFERENCES items (id),
    CONSTRAINT fk_claims_applicant FOREIGN KEY (applicant_id) REFERENCES users (id),
    INDEX idx_claims_item (item_id, status),
    INDEX idx_claims_applicant (applicant_id, created_at DESC)
);

CREATE TABLE IF NOT EXISTS reports (
    id CHAR(36) PRIMARY KEY,
    reporter_id CHAR(36) NOT NULL,
    item_id CHAR(36) NOT NULL,
    reason_code VARCHAR(24) NOT NULL,
    description VARCHAR(500) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    handler_id CHAR(36) NULL,
    resolution_action VARCHAR(24) NULL,
    resolution_note VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMP NULL,
    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users (id),
    CONSTRAINT fk_reports_item FOREIGN KEY (item_id) REFERENCES items (id),
    INDEX idx_reports_status (status, created_at DESC)
);

CREATE TABLE IF NOT EXISTS notifications (
    id CHAR(36) PRIMARY KEY,
    recipient_id CHAR(36) NOT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(80) NOT NULL,
    content VARCHAR(300) NOT NULL,
    target_type VARCHAR(16) NOT NULL,
    target_id CHAR(36) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id) REFERENCES users (id),
    INDEX idx_notifications_inbox (recipient_id, is_read, created_at DESC)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id CHAR(36) PRIMARY KEY,
    actor_id CHAR(36) NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id CHAR(36) NOT NULL,
    summary VARCHAR(300) NOT NULL,
    metadata JSON NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_audit_logs_created (created_at DESC)
);
