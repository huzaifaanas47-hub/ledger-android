-- Run once in phpMyAdmin (SQL tab). Tables use the lk_ prefix so they never clash with your other apps.
CREATE TABLE IF NOT EXISTS lk_users (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  business VARCHAR(120) NOT NULL DEFAULT '',
  phone VARCHAR(20) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  fail_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
  locked_until DATETIME NULL,
  created_at DATETIME NOT NULL,
  UNIQUE KEY uq_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS lk_tokens (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  token_hash CHAR(64) NOT NULL,
  created_at DATETIME NOT NULL,
  UNIQUE KEY uq_token (token_hash),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS lk_parties (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  name VARCHAR(100) NOT NULL,
  phone VARCHAR(20) NOT NULL DEFAULT '',
  type ENUM('customer','supplier') NOT NULL DEFAULT 'customer',
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  KEY idx_user (user_id, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS lk_entries (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  party_id INT UNSIGNED NOT NULL,
  kind ENUM('gave','got') NOT NULL,
  amount DECIMAL(14,2) NOT NULL,
  note VARCHAR(255) NOT NULL DEFAULT '',
  entry_date DATE NOT NULL,
  created_at DATETIME NOT NULL,
  KEY idx_party (party_id, entry_date),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Phase 2: cash book (money in / money out, not tied to a party)
CREATE TABLE IF NOT EXISTS lk_cash (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  kind ENUM('in','out') NOT NULL,
  category VARCHAR(40) NOT NULL DEFAULT 'General',
  amount DECIMAL(14,2) NOT NULL,
  note VARCHAR(255) NOT NULL DEFAULT '',
  mode ENUM('cash','online') NOT NULL DEFAULT 'cash',
  account VARCHAR(60) NOT NULL DEFAULT '',
  entry_date DATE NOT NULL,
  created_at DATETIME NOT NULL,
  KEY idx_user_date (user_id, entry_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
