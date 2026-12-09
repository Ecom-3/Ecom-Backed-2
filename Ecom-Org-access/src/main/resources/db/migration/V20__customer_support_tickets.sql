CREATE TABLE customer_support_tickets (
  id BINARY(16) NOT NULL PRIMARY KEY,
  customer_id BINARY(16) NOT NULL,
  message VARCHAR(4000) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_support_ticket_customer FOREIGN KEY (customer_id) REFERENCES app_customers(id),
  INDEX idx_support_ticket_customer_created (customer_id, created_at)
);
