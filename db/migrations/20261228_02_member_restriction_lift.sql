ALTER TABLE member_restrictions
    ADD COLUMN lifted_at DATETIME NULL,
    ADD COLUMN lifted_by BIGINT NULL,
    ADD COLUMN lift_reason VARCHAR(300) NULL,
    ADD CONSTRAINT fk_member_restriction_lifted_by FOREIGN KEY (lifted_by) REFERENCES members (member_id) ON DELETE SET NULL;
