-- =====================================================================
-- =====================================================================

CREATE
DATABASE IF NOT EXISTS heartbit;
USE
heartbit;

SET NAMES utf8mb4;
SET
FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS member_restrictions;
DROP TABLE IF EXISTS reports;
DROP TABLE IF EXISTS blocks;
DROP TABLE IF EXISTS member_coupons;
DROP TABLE IF EXISTS coupons;
DROP TABLE IF EXISTS ratings;
DROP TABLE IF EXISTS host_applications;
DROP TABLE IF EXISTS verifications;
DROP TABLE IF EXISTS chat_messages;
DROP TABLE IF EXISTS chat_room_members;
DROP TABLE IF EXISTS chat_rooms;
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS subscriptions;
DROP TABLE IF EXISTS subscription_plans;
DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS participations;
DROP TABLE IF EXISTS post_likes;
DROP TABLE IF EXISTS comments;
DROP TABLE IF EXISTS post_cancellation_requests;
DROP TABLE IF EXISTS posts;
DROP TABLE IF EXISTS member_agreements;
DROP TABLE IF EXISTS follows;
DROP TABLE IF EXISTS profile_images;
DROP TABLE IF EXISTS profiles;
DROP TABLE IF EXISTS member_tags;
DROP TABLE IF EXISTS tags;
DROP TABLE IF EXISTS members;

SET
FOREIGN_KEY_CHECKS = 1;

-- ---------------------------------------------------------------------
-- Member (회원)
-- ---------------------------------------------------------------------
CREATE TABLE members
(
    member_id  BIGINT       NOT NULL AUTO_INCREMENT,
    email      VARCHAR(100) NOT NULL,
    password   VARCHAR(255) NOT NULL,
    name       VARCHAR(30) NULL,
    nickname   VARCHAR(30)  NOT NULL,
    gender     VARCHAR(10)  NOT NULL,
    birth_date DATE         NOT NULL,
    phone      VARCHAR(20)  NOT NULL,
    role       VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status     VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted_at DATETIME NULL,
    PRIMARY KEY (member_id),
    UNIQUE KEY uk_member_email (email),
    UNIQUE KEY uk_member_nickname (nickname),
    UNIQUE KEY uk_member_phone (phone),
    KEY        idx_member_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '회원';

-- ---------------------------------------------------------------------
-- Tag (관심, 매력)
-- ---------------------------------------------------------------------
CREATE TABLE tags
(
    tag_id   BIGINT      NOT NULL AUTO_INCREMENT,
    tag_type VARCHAR(20) NOT NULL,
    name     VARCHAR(50) NOT NULL,
    PRIMARY KEY (tag_id),
    UNIQUE KEY uk_tag_tag_type_name (tag_type, name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '관심, 매력';

-- ---------------------------------------------------------------------
-- Member_tag (회원별 매력, 관심 설정)
-- ---------------------------------------------------------------------
CREATE TABLE member_tags
(
    member_tag_id BIGINT NOT NULL AUTO_INCREMENT,
    member_id     BIGINT NOT NULL,
    tag_id        BIGINT NOT NULL,
    PRIMARY KEY (member_tag_id),
    UNIQUE KEY uk_member_tag_member_tag (member_id, tag_id),
    CONSTRAINT fk_member_tag_member FOREIGN KEY (member_id) REFERENCES members (member_id) ON DELETE CASCADE,
    CONSTRAINT fk_member_tag_tag FOREIGN KEY (tag_id) REFERENCES tags (tag_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '회원별 매력, 관심 설정';

-- ---------------------------------------------------------------------
-- Profile (프로필) - member와 1:1
-- ---------------------------------------------------------------------
CREATE TABLE profiles
(
    profile_id              BIGINT        NOT NULL AUTO_INCREMENT,
    member_id               BIGINT        NOT NULL,
    representative_image_id BIGINT NULL,
    introduction            VARCHAR(1000) NULL,
    job                     VARCHAR(50) NULL,
    region                  VARCHAR(50) NULL,
    height                  SMALLINT NULL,
    mbti                    CHAR(4) NULL,
    meeting_purpose         VARCHAR(20) NULL,
    rating_avg              DECIMAL(2, 1) NOT NULL DEFAULT 0.0,
    rating_count            INT           NOT NULL DEFAULT 0,
    created_at              DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (profile_id),
    UNIQUE KEY uk_profile_member_id (member_id),
    CONSTRAINT fk_profile_member FOREIGN KEY (member_id) REFERENCES members (member_id) ON DELETE CASCADE,
    CONSTRAINT chk_profile_rating CHECK (rating_avg BETWEEN 0 AND 5)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '프로필';

-- ---------------------------------------------------------------------
-- Profile_image (프로필 이미지)
-- ---------------------------------------------------------------------
CREATE TABLE profile_images
(
    image_id   BIGINT       NOT NULL AUTO_INCREMENT,
    member_id  BIGINT       NOT NULL,
    image_url  VARCHAR(500) NOT NULL,
    sort_order TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (image_id),
    CONSTRAINT fk_profile_image_member FOREIGN KEY (member_id) REFERENCES members (member_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '프로필 이미지';
ALTER TABLE profiles
    ADD CONSTRAINT fk_profile_representative_image FOREIGN KEY (representative_image_id)
    REFERENCES profile_images (image_id) ON DELETE SET NULL;

-- ---------------------------------------------------------------------
-- Follow (팔로우)
-- ---------------------------------------------------------------------
CREATE TABLE follows
(
    follow_id    BIGINT   NOT NULL AUTO_INCREMENT,
    follower_id  BIGINT   NOT NULL,
    following_id BIGINT   NOT NULL,
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (follow_id),
    UNIQUE KEY uk_follow_follower_following (follower_id, following_id),
    KEY          idx_follow_following (following_id),
    CONSTRAINT fk_follow_follower FOREIGN KEY (follower_id) REFERENCES members (member_id) ON DELETE CASCADE,
    CONSTRAINT fk_follow_following FOREIGN KEY (following_id) REFERENCES members (member_id) ON DELETE CASCADE,
    CONSTRAINT chk_follow_self CHECK (follower_id <> following_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '팔로우';

-- ---------------------------------------------------------------------
-- Member_agreement (이용 약관 동의)
-- ---------------------------------------------------------------------
CREATE TABLE member_agreements
(
    agreement_id  BIGINT      NOT NULL AUTO_INCREMENT,
    member_id     BIGINT      NOT NULL,
    terms_type    VARCHAR(30) NOT NULL,
    terms_version VARCHAR(10) NOT NULL,
    agreed        BOOLEAN     NOT NULL,
    agreed_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (agreement_id),
    UNIQUE KEY uk_member_agreement_member_terms_type_terms_version (member_id, terms_type, terms_version),
    CONSTRAINT fk_member_agreement_member FOREIGN KEY (member_id) REFERENCES members (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '이용 약관 동의';

-- ---------------------------------------------------------------------
-- Post (게시글)
-- ---------------------------------------------------------------------
CREATE TABLE posts
(
    post_id         BIGINT       NOT NULL AUTO_INCREMENT,
    member_id       BIGINT       NOT NULL,
    match_type      VARCHAR(20)  NOT NULL,
    title           VARCHAR(100) NOT NULL,
    content         TEXT         NOT NULL,
    image_url       VARCHAR(500) NULL,
    meeting_purpose VARCHAR(20) NULL,
    region          VARCHAR(50)  NOT NULL,
    place           VARCHAR(100) NULL,
    meet_at         DATETIME     NOT NULL,
    male_capacity   TINYINT      NOT NULL DEFAULT 1,
    female_capacity TINYINT      NOT NULL DEFAULT 1,
    status          VARCHAR(20)  NOT NULL DEFAULT 'RECRUITING',
    fee             INT          NOT NULL DEFAULT 0,
    view_count      INT          NOT NULL DEFAULT 0,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at       DATETIME NULL,
    deleted_at      DATETIME NULL,
    PRIMARY KEY (post_id),
    KEY             idx_post_filter (match_type, region, meet_at),
    KEY             idx_post_status_meet (status, meet_at),
    CONSTRAINT fk_post_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT chk_post_capacity CHECK (male_capacity >= 0 AND female_capacity >= 0 AND
                                        male_capacity + female_capacity >= 2),
    CONSTRAINT chk_post_fee CHECK (fee >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '게시글';

-- ---------------------------------------------------------------------
-- PostCancellationRequest (확정 모임 취소 신청)
-- ---------------------------------------------------------------------
CREATE TABLE post_cancellation_requests
(
    request_id    BIGINT       NOT NULL AUTO_INCREMENT,
    post_id       BIGINT       NOT NULL,
    requester_id  BIGINT       NOT NULL,
    reason        VARCHAR(500) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    reviewer_id   BIGINT       NULL,
    review_reason VARCHAR(500) NULL,
    requested_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at    DATETIME     NULL,

    PRIMARY KEY (request_id),

    KEY idx_cancellation_post_status (post_id, status),

    CONSTRAINT fk_cancellation_post
        FOREIGN KEY (post_id) REFERENCES posts (post_id),

    CONSTRAINT fk_cancellation_requester
        FOREIGN KEY (requester_id) REFERENCES members (member_id),

    CONSTRAINT fk_cancellation_reviewer
        FOREIGN KEY (reviewer_id) REFERENCES members (member_id)

) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci
  COMMENT = '확정 모임 취소 신청';

-- ---------------------------------------------------------------------
-- Comment (댓글, 대댓글)
-- ---------------------------------------------------------------------
CREATE TABLE comments
(
    comment_id BIGINT       NOT NULL AUTO_INCREMENT,
    post_id    BIGINT       NOT NULL,
    member_id  BIGINT       NOT NULL,
    parent_id  BIGINT NULL,
    content    VARCHAR(500) NOT NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted_at DATETIME NULL,
    PRIMARY KEY (comment_id),
    KEY        idx_comment_post_created (post_id, created_at),
    CONSTRAINT fk_comment_post FOREIGN KEY (post_id) REFERENCES posts (post_id),
    CONSTRAINT fk_comment_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_comment_parent FOREIGN KEY (parent_id) REFERENCES comments (comment_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '댓글, 대댓글';

-- ---------------------------------------------------------------------
-- PostLike (게시글 좋아요)
-- ---------------------------------------------------------------------
CREATE TABLE post_likes
(
    post_like_id BIGINT   NOT NULL AUTO_INCREMENT,
    post_id      BIGINT   NOT NULL,
    member_id    BIGINT   NOT NULL,
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (post_like_id),
    UNIQUE KEY uk_post_like_post_member (post_id, member_id),
    CONSTRAINT fk_post_like_post FOREIGN KEY (post_id) REFERENCES posts (post_id),
    CONSTRAINT fk_post_like_member FOREIGN KEY (member_id) REFERENCES members (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '게시글 좋아요';


-- ---------------------------------------------------------------------
-- Participation (참여자 목록)
-- ---------------------------------------------------------------------
CREATE TABLE participations
(
    participation_id BIGINT      NOT NULL AUTO_INCREMENT,
    post_id          BIGINT      NOT NULL,
    member_id        BIGINT      NOT NULL,
    is_host          BOOLEAN     NOT NULL DEFAULT FALSE,
    message          VARCHAR(300) NULL,
    status           VARCHAR(20) NOT NULL DEFAULT 'APPLIED',
    decided_at       DATETIME NULL,
    created_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (participation_id),
    UNIQUE KEY uk_participation_post_member (post_id, member_id),
    KEY              idx_participation_member_status (member_id, status),
    CONSTRAINT fk_participation_post FOREIGN KEY (post_id) REFERENCES posts (post_id),
    CONSTRAINT fk_participation_member FOREIGN KEY (member_id) REFERENCES members (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '참여자 목록';

-- ---------------------------------------------------------------------
-- Notification (알림)
-- target_type / target_id : 대상 종류별 다형 참조 (FK 제약 없음)
-- ---------------------------------------------------------------------
CREATE TABLE notifications
(
    notification_id BIGINT       NOT NULL AUTO_INCREMENT,
    receiver_id     BIGINT       NOT NULL,
    sender_id       BIGINT NULL,
    noti_type       VARCHAR(30)  NOT NULL,
    target_type     VARCHAR(30) NULL,
    target_id       BIGINT NULL,
    content         VARCHAR(255) NOT NULL,
    is_read         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notification_id),
    KEY             idx_noti_receiver_read (receiver_id, is_read, created_at),
    CONSTRAINT fk_notification_receiver FOREIGN KEY (receiver_id) REFERENCES members (member_id),
    CONSTRAINT fk_notification_sender FOREIGN KEY (sender_id) REFERENCES members (member_id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '알림';

-- ---------------------------------------------------------------------
-- Subscription_plan (구독 플랜)
-- ---------------------------------------------------------------------
CREATE TABLE subscription_plans
(
    plan_id       BIGINT      NOT NULL AUTO_INCREMENT,
    plan_type     VARCHAR(20) NOT NULL,
    name          VARCHAR(50) NOT NULL,
    price         INT         NOT NULL,
    duration_days INT         NOT NULL,
    description   VARCHAR(500) NULL,
    is_active     BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (plan_id),
    CONSTRAINT chk_plan_price CHECK (price >= 0 AND duration_days > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '구독 플랜';

-- ---------------------------------------------------------------------
-- Subscription (구독)
-- ---------------------------------------------------------------------
CREATE TABLE subscriptions
(
    subscription_id BIGINT      NOT NULL AUTO_INCREMENT,
    member_id       BIGINT      NOT NULL,
    plan_id         BIGINT      NOT NULL,
    start_at        DATETIME    NOT NULL,
    end_at          DATETIME    NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    auto_renew      BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (subscription_id),
    KEY             idx_subscription_member_status (member_id, status, end_at),
    CONSTRAINT fk_subscription_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_subscription_plan FOREIGN KEY (plan_id) REFERENCES subscription_plans (plan_id),
    CONSTRAINT chk_subscription_period CHECK (end_at > start_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '구독';

-- ---------------------------------------------------------------------
-- Payment (결제)
-- ---------------------------------------------------------------------
CREATE TABLE payments
(
    payment_id       BIGINT      NOT NULL AUTO_INCREMENT,
    member_id        BIGINT      NOT NULL,
    payment_type     VARCHAR(20) NOT NULL,
    subscription_id  BIGINT NULL,
    participation_id BIGINT NULL,
    plan_id          BIGINT               DEFAULT NULL,
    order_no         VARCHAR(50) NOT NULL,
    pg_tid           VARCHAR(200) NULL,
    amount           INT         NOT NULL,
    method           VARCHAR(20) NULL,
    status           VARCHAR(20) NOT NULL DEFAULT 'READY',
    paid_at          DATETIME NULL,
    refunded_at      DATETIME NULL,
    settled_at       DATETIME NULL,          -- 내 변경: 정산 완료 시각 (refunded_at 바로 뒤, ALTER문의 AFTER refunded_at과 같은 위치)
    created_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (payment_id),
    UNIQUE KEY uk_payment_order_no (order_no),
    UNIQUE KEY uk_payment_pg_tid (pg_tid),
    KEY              idx_payment_member_created (member_id, created_at),
    CONSTRAINT fk_payment_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_payment_subscription FOREIGN KEY (subscription_id) REFERENCES subscriptions (subscription_id),
    CONSTRAINT fk_payment_participation FOREIGN KEY (participation_id) REFERENCES participations (participation_id),
    CONSTRAINT fk_payment_plan FOREIGN KEY (plan_id) REFERENCES subscription_plans (plan_id),
    CONSTRAINT chk_payment_amount CHECK (amount >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '결제';

-- ---------------------------------------------------------------------
-- Chat_room (채팅 방)
-- ---------------------------------------------------------------------
CREATE TABLE chat_rooms
(
    room_id    BIGINT      NOT NULL AUTO_INCREMENT,
    room_type  VARCHAR(20) NOT NULL,
    post_id    BIGINT NULL,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (room_id),
    UNIQUE KEY uk_chat_room_post (post_id),
    CONSTRAINT fk_chat_room_post FOREIGN KEY (post_id) REFERENCES posts (post_id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '채팅 방';

-- ---------------------------------------------------------------------
-- Chat_room_member (채팅방 회원 목록)
-- last_read_message_id : chat_message.message_id 값 저장 (FK 제약 없음)
-- ---------------------------------------------------------------------
CREATE TABLE chat_room_members
(
    room_member_id       BIGINT   NOT NULL AUTO_INCREMENT,
    room_id              BIGINT   NOT NULL,
    member_id            BIGINT   NOT NULL,
    last_read_message_id BIGINT NULL,
    joined_at            DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    left_at              DATETIME NULL,
    PRIMARY KEY (room_member_id),
    UNIQUE KEY uk_chat_room_member_room_member (room_id, member_id),
    CONSTRAINT fk_chat_room_member_room FOREIGN KEY (room_id) REFERENCES chat_rooms (room_id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_room_member_member FOREIGN KEY (member_id) REFERENCES members (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '채팅방 회원 목록';

-- ---------------------------------------------------------------------
-- Chat_message (채팅방 메시지)
-- ---------------------------------------------------------------------
CREATE TABLE chat_messages
(
    message_id   BIGINT        NOT NULL AUTO_INCREMENT,
    room_id      BIGINT        NOT NULL,
    sender_id    BIGINT        NOT NULL,
    message_type VARCHAR(10)   NOT NULL DEFAULT 'TEXT',
    content      VARCHAR(1000) NOT NULL,
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (message_id),
    KEY          idx_chat_message_room (room_id, message_id),
    CONSTRAINT fk_chat_message_room FOREIGN KEY (room_id) REFERENCES chat_rooms (room_id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_message_sender FOREIGN KEY (sender_id) REFERENCES members (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '채팅방 메시지';

-- ---------------------------------------------------------------------
-- Verification (PASS, 이메일 인증)
-- ---------------------------------------------------------------------
CREATE TABLE verifications
(
    verification_id BIGINT      NOT NULL AUTO_INCREMENT,
    member_id       BIGINT      NOT NULL,
    verify_type     VARCHAR(20) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ci_hash         VARCHAR(255) NULL,
    verified_value  VARCHAR(255) NULL,
    verified_at     DATETIME NULL,
    created_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (verification_id),
    UNIQUE KEY uk_verification_member_verify_type (member_id, verify_type),
    KEY             idx_verification_ci (ci_hash),
    CONSTRAINT fk_verification_member FOREIGN KEY (member_id) REFERENCES members (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'PASS, 이메일 인증';

-- ---------------------------------------------------------------------
-- Host_application (주선자 신청)
-- ---------------------------------------------------------------------
CREATE TABLE host_applications
(
    application_id  BIGINT      NOT NULL AUTO_INCREMENT,
    member_id       BIGINT      NOT NULL,
    subscription_id BIGINT NULL,
    introduction    VARCHAR(1000) NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewer_id     BIGINT NULL,
    reject_reason   VARCHAR(300) NULL,
    reviewed_at     DATETIME NULL,
    created_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (application_id),
    CONSTRAINT fk_host_application_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_host_application_subscription FOREIGN KEY (subscription_id) REFERENCES subscriptions (subscription_id),
    CONSTRAINT fk_host_application_reviewer FOREIGN KEY (reviewer_id) REFERENCES members (member_id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '주선자 신청';

-- ---------------------------------------------------------------------
-- Rating (주선자 평점)
-- ---------------------------------------------------------------------
CREATE TABLE ratings
(
    rating_id  BIGINT   NOT NULL AUTO_INCREMENT,
    post_id    BIGINT   NOT NULL,
    rater_id   BIGINT   NOT NULL,
    ratee_id   BIGINT   NOT NULL,
    score      TINYINT  NOT NULL,
    comment    VARCHAR(300) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (rating_id),
    UNIQUE KEY uk_rating_post_rater_ratee (post_id, rater_id, ratee_id),
    KEY        idx_rating_ratee (ratee_id),
    CONSTRAINT fk_rating_post FOREIGN KEY (post_id) REFERENCES posts (post_id),
    CONSTRAINT fk_rating_rater FOREIGN KEY (rater_id) REFERENCES members (member_id),
    CONSTRAINT fk_rating_ratee FOREIGN KEY (ratee_id) REFERENCES members (member_id),
    CONSTRAINT chk_rating_score CHECK (score BETWEEN 1 AND 5),
    CONSTRAINT chk_rating_self CHECK (rater_id <> ratee_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '주선자 평점';

-- ---------------------------------------------------------------------
-- Coupon (쿠폰)
-- ---------------------------------------------------------------------
CREATE TABLE coupons
(
    coupon_id      BIGINT      NOT NULL AUTO_INCREMENT,
    name           VARCHAR(50) NOT NULL,
    discount_type  VARCHAR(10) NOT NULL,
    discount_value INT         NOT NULL,
    valid_from     DATETIME    NOT NULL,
    valid_until    DATETIME    NOT NULL,
    created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (coupon_id),
    CONSTRAINT chk_coupon_value CHECK (discount_value > 0),
    CONSTRAINT chk_coupon_period CHECK (valid_until > valid_from)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '쿠폰';

-- ---------------------------------------------------------------------
-- Member_coupon (회원 쿠폰)
-- ---------------------------------------------------------------------
CREATE TABLE member_coupons
(
    member_coupon_id BIGINT   NOT NULL AUTO_INCREMENT,
    member_id        BIGINT   NOT NULL,
    coupon_id        BIGINT   NOT NULL,
    payment_id       BIGINT NULL,
    issued_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    used_at          DATETIME NULL,
    PRIMARY KEY (member_coupon_id),
    CONSTRAINT fk_member_coupon_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_member_coupon_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (coupon_id),
    CONSTRAINT fk_member_coupon_payment FOREIGN KEY (payment_id) REFERENCES payments (payment_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '회원 쿠폰';

-- ---------------------------------------------------------------------
-- Block (차단)
-- ---------------------------------------------------------------------
CREATE TABLE blocks
(
    block_id   BIGINT      NOT NULL AUTO_INCREMENT,
    blocker_id BIGINT      NOT NULL,
    blocked_id BIGINT      NOT NULL,
    block_type VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (block_id),
    UNIQUE KEY uk_block_blocker_blocked (blocker_id, blocked_id),
    KEY        idx_block_blocked (blocked_id),
    CONSTRAINT fk_block_blocker FOREIGN KEY (blocker_id) REFERENCES members (member_id) ON DELETE CASCADE,
    CONSTRAINT fk_block_blocked FOREIGN KEY (blocked_id) REFERENCES members (member_id) ON DELETE CASCADE,
    CONSTRAINT chk_block_self CHECK (blocker_id <> blocked_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '차단';

-- ---------------------------------------------------------------------
-- Report (신고)
-- target_type / target_id : 대상 종류별 다형 참조 (FK 제약 없음)
-- ---------------------------------------------------------------------
CREATE TABLE reports
(
    report_id          BIGINT      NOT NULL AUTO_INCREMENT,
    reporter_id        BIGINT      NOT NULL,
    reported_member_id BIGINT      NOT NULL,
    target_type        VARCHAR(20) NOT NULL,
    target_id          VARCHAR(30) NULL,
    reason             VARCHAR(30) NOT NULL,
    detail             VARCHAR(1000) NULL,
    target_snapshot    MEDIUMTEXT NULL,
    status             VARCHAR(20) NOT NULL DEFAULT 'RECEIVED',
    handler_id         BIGINT NULL,
    handled_at         DATETIME NULL,
    created_at         DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (report_id),
    KEY                idx_report_status_created (status, created_at),
    UNIQUE KEY uk_report_reporter_target (reporter_id, target_type, target_id),
    CONSTRAINT fk_report_reporter FOREIGN KEY (reporter_id) REFERENCES members (member_id),
    CONSTRAINT fk_report_reported_member FOREIGN KEY (reported_member_id) REFERENCES members (member_id),
    CONSTRAINT fk_report_handler FOREIGN KEY (handler_id) REFERENCES members (member_id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '신고';

-- ---------------------------------------------------------------------
-- Member_restriction (회원 제재)
-- ---------------------------------------------------------------------
CREATE TABLE member_restrictions
(
    restriction_id   BIGINT       NOT NULL AUTO_INCREMENT,
    member_id        BIGINT       NOT NULL,
    restriction_type VARCHAR(20)  NOT NULL,
    report_id        BIGINT NULL,
    admin_id         BIGINT       NOT NULL,
    reason           VARCHAR(300) NOT NULL,
    start_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    end_at           DATETIME NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lifted_at        DATETIME NULL,
    lifted_by        BIGINT NULL,
    lift_reason      VARCHAR(300) NULL,
    PRIMARY KEY (restriction_id),
    KEY              idx_restriction_member_end (member_id, end_at),
    CONSTRAINT fk_member_restriction_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_member_restriction_report FOREIGN KEY (report_id) REFERENCES reports (report_id) ON DELETE SET NULL,
    CONSTRAINT fk_member_restriction_admin FOREIGN KEY (admin_id) REFERENCES members (member_id),
    CONSTRAINT fk_member_restriction_lifted_by FOREIGN KEY (lifted_by) REFERENCES members (member_id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '회원 제재';