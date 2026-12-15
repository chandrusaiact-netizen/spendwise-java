-- SpendWise schema. Money is DECIMAL(14,2); timestamps are stored in UTC.

CREATE TABLE users (
  id                     BIGINT AUTO_INCREMENT PRIMARY KEY,
  name                   VARCHAR(80)  NOT NULL,
  email                  VARCHAR(254) NOT NULL,
  password_hash          VARCHAR(100) NOT NULL,
  currency               VARCHAR(3)   NOT NULL DEFAULT 'INR',
  theme                  VARCHAR(10)  NOT NULL DEFAULT 'system',
  email_reminders        BOOLEAN      NOT NULL DEFAULT FALSE,
  notify_budgets         BOOLEAN      NOT NULL DEFAULT TRUE,
  notify_subscriptions   BOOLEAN      NOT NULL DEFAULT TRUE,
  notify_goals           BOOLEAN      NOT NULL DEFAULT TRUE,
  voice_replies          BOOLEAN      NOT NULL DEFAULT TRUE,
  voice_rate             DOUBLE       NOT NULL DEFAULT 1,
  onboarding_completed   BOOLEAN      NOT NULL DEFAULT FALSE,
  monthly_income         DECIMAL(14,2),
  primary_goal           VARCHAR(20),
  monthly_savings_target DECIMAL(14,2),
  investing_interest     VARCHAR(10),
  interaction_mode       VARCHAR(10),
  created_at             DATETIME(6)  NOT NULL,
  updated_at             DATETIME(6)  NOT NULL,
  CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE user_spend_categories (
  user_id   BIGINT      NOT NULL,
  position  INT         NOT NULL,
  category  VARCHAR(40) NOT NULL,
  PRIMARY KEY (user_id, position),
  CONSTRAINT fk_spend_categories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- Only a SHA-256 hash of each refresh token is stored, so tokens can be rotated and revoked.
CREATE TABLE refresh_tokens (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT      NOT NULL,
  token_hash  VARCHAR(64) NOT NULL,
  family      VARCHAR(36) NOT NULL,
  expires_at  DATETIME(6) NOT NULL,
  revoked_at  DATETIME(6),
  user_agent  VARCHAR(300),
  created_at  DATETIME(6) NOT NULL,
  CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),
  CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family);
CREATE INDEX ix_refresh_tokens_expires ON refresh_tokens (expires_at);

CREATE TABLE categories (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT      NOT NULL,
  name        VARCHAR(40) NOT NULL,
  type        VARCHAR(10) NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  CONSTRAINT uq_categories UNIQUE (user_id, type, name),
  CONSTRAINT fk_categories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE receipt_scans (
  id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id             BIGINT       NOT NULL,
  stored_file         VARCHAR(60)  NOT NULL,
  mime_type           VARCHAR(40)  NOT NULL,
  merchant            VARCHAR(200),
  receipt_date        DATETIME(6),
  total               DECIMAL(14,2),
  suggested_category  VARCHAR(40),
  raw_text            VARCHAR(5000),
  confidence          DOUBLE,
  status              VARCHAR(20)  NOT NULL,
  error               VARCHAR(300),
  transaction_id      BIGINT,
  created_at          DATETIME(6)  NOT NULL,
  updated_at          DATETIME(6)  NOT NULL,
  CONSTRAINT fk_receipt_scans_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE receipt_items (
  receipt_id  BIGINT        NOT NULL,
  position    INT           NOT NULL,
  name        VARCHAR(80)   NOT NULL,
  amount      DECIMAL(14,2) NOT NULL,
  PRIMARY KEY (receipt_id, position),
  CONSTRAINT fk_receipt_items_receipt FOREIGN KEY (receipt_id) REFERENCES receipt_scans (id) ON DELETE CASCADE
);

CREATE TABLE transactions (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id          BIGINT        NOT NULL,
  title            VARCHAR(100)  NOT NULL,
  amount           DECIMAL(14,2) NOT NULL,
  type             VARCHAR(10)   NOT NULL,
  category         VARCHAR(40)   NOT NULL,
  occurred_at      DATETIME(6)   NOT NULL,
  payment_method   VARCHAR(20)   NOT NULL,
  description      VARCHAR(500)  NOT NULL,
  receipt_url      VARCHAR(120),
  attachment_file  VARCHAR(60),
  receipt_scan_id  BIGINT,
  created_at       DATETIME(6)   NOT NULL,
  updated_at       DATETIME(6)   NOT NULL,
  CONSTRAINT ck_transactions_amount CHECK (amount > 0),
  CONSTRAINT fk_transactions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_transactions_scan FOREIGN KEY (receipt_scan_id) REFERENCES receipt_scans (id) ON DELETE SET NULL
);
CREATE INDEX ix_transactions_user_date ON transactions (user_id, occurred_at);
CREATE INDEX ix_transactions_user_category ON transactions (user_id, type, category, occurred_at);

CREATE TABLE budgets (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id       BIGINT        NOT NULL,
  category      VARCHAR(40)   NOT NULL,
  limit_amount  DECIMAL(14,2) NOT NULL,
  budget_month  INT           NOT NULL,
  budget_year   INT           NOT NULL,
  created_at    DATETIME(6)   NOT NULL,
  updated_at    DATETIME(6)   NOT NULL,
  CONSTRAINT uq_budgets UNIQUE (user_id, budget_year, budget_month, category),
  CONSTRAINT fk_budgets_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE subscriptions (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id            BIGINT        NOT NULL,
  name               VARCHAR(80)   NOT NULL,
  amount             DECIMAL(14,2) NOT NULL,
  billing_cycle      VARCHAR(10)   NOT NULL,
  category           VARCHAR(40)   NOT NULL,
  next_payment_date  DATETIME(6)   NOT NULL,
  start_date         DATETIME(6)   NOT NULL,
  status             VARCHAR(10)   NOT NULL,
  description        VARCHAR(300)  NOT NULL,
  created_at         DATETIME(6)   NOT NULL,
  updated_at         DATETIME(6)   NOT NULL,
  CONSTRAINT fk_subscriptions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX ix_subscriptions_due ON subscriptions (user_id, status, next_payment_date);

CREATE TABLE savings_goals (
  id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id              BIGINT        NOT NULL,
  name                 VARCHAR(80)   NOT NULL,
  target_amount        DECIMAL(14,2) NOT NULL,
  current_amount       DECIMAL(14,2) NOT NULL,
  target_date          DATETIME(6),
  description          VARCHAR(300)  NOT NULL,
  milestones_notified  VARCHAR(30)   NOT NULL,
  created_at           DATETIME(6)   NOT NULL,
  updated_at           DATETIME(6)   NOT NULL,
  CONSTRAINT fk_savings_goals_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE savings_contributions (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id            BIGINT        NOT NULL,
  goal_id            BIGINT        NOT NULL,
  amount             DECIMAL(14,2) NOT NULL,
  contribution_date  DATETIME(6)   NOT NULL,
  note               VARCHAR(200)  NOT NULL,
  created_at         DATETIME(6)   NOT NULL,
  CONSTRAINT fk_contributions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_contributions_goal FOREIGN KEY (goal_id) REFERENCES savings_goals (id) ON DELETE CASCADE
);
CREATE INDEX ix_contributions_user_date ON savings_contributions (user_id, contribution_date);

CREATE TABLE notifications (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id     BIGINT       NOT NULL,
  title       VARCHAR(120) NOT NULL,
  message     VARCHAR(500) NOT NULL,
  type        VARCHAR(20)  NOT NULL,
  is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
  link        VARCHAR(100),
  dedupe_key  VARCHAR(150),              -- stops the same alert being created twice
  created_at  DATETIME(6)  NOT NULL,
  CONSTRAINT uq_notifications_dedupe UNIQUE (user_id, dedupe_key),
  CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX ix_notifications_list ON notifications (user_id, is_read, created_at);
