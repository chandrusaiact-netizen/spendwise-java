-- The bank's own reference (UPI transaction ID, UTR...) lets us spot a payment that was already imported.
ALTER TABLE transactions ADD COLUMN bank_ref VARCHAR(40);
CREATE INDEX ix_transactions_bank_ref ON transactions (user_id, bank_ref);
