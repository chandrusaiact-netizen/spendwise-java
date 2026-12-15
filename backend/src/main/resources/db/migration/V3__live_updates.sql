-- One private link per user. The iPhone sends bank messages to it. Only a hash of the link's secret is kept.
CREATE TABLE bank_links (
  user_id             BIGINT       PRIMARY KEY,
  token_hash          VARCHAR(64)  NOT NULL,
  created_at          DATETIME(6)  NOT NULL,
  last_received_at    DATETIME(6),
  last_result         VARCHAR(200),
  last_transaction_id BIGINT,
  CONSTRAINT uq_bank_links_hash UNIQUE (token_hash),
  CONSTRAINT fk_bank_links_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- Fingerprints of recent messages, so a message that arrives twice is saved once. The text is never stored.
CREATE TABLE bank_messages (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id        BIGINT      NOT NULL,
  fingerprint    VARCHAR(64) NOT NULL,
  transaction_id BIGINT      NOT NULL,
  created_at     DATETIME(6) NOT NULL,
  CONSTRAINT uq_bank_messages UNIQUE (user_id, fingerprint),
  CONSTRAINT fk_bank_messages_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX ix_bank_messages_recent ON bank_messages (user_id, created_at);
