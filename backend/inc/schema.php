<?php
// Creates every table, and upgrades older installs. Runs once per version, by itself.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

function run_migrations() {
    $pdo = db();
    $E = ' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4';

    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_meta (k VARCHAR(40) PRIMARY KEY, v VARCHAR(255) NOT NULL)$E");

    // ---- version 1 (original app) ----
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_users (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        name VARCHAR(100) NOT NULL,
        business VARCHAR(120) NOT NULL DEFAULT '',
        phone VARCHAR(20) NOT NULL,
        password_hash VARCHAR(255) NOT NULL,
        fail_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
        locked_until DATETIME NULL,
        created_at DATETIME NOT NULL,
        UNIQUE KEY uq_phone (phone))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_tokens (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        token_hash CHAR(64) NOT NULL,
        created_at DATETIME NOT NULL,
        UNIQUE KEY uq_token (token_hash),
        KEY idx_user (user_id))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_parties (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        name VARCHAR(100) NOT NULL,
        phone VARCHAR(20) NOT NULL DEFAULT '',
        type ENUM('customer','supplier') NOT NULL DEFAULT 'customer',
        deleted TINYINT(1) NOT NULL DEFAULT 0,
        created_at DATETIME NOT NULL,
        KEY idx_user (user_id, deleted))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_entries (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        party_id INT UNSIGNED NOT NULL,
        kind ENUM('gave','got') NOT NULL,
        amount DECIMAL(14,2) NOT NULL,
        note VARCHAR(255) NOT NULL DEFAULT '',
        entry_date DATE NOT NULL,
        created_at DATETIME NOT NULL,
        KEY idx_party (party_id, entry_date),
        KEY idx_user (user_id))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_cash (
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
        KEY idx_user_date (user_id, entry_date))$E");

    // ---- version 2: businesses, stock, bills, staff ----
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_businesses (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        name VARCHAR(120) NOT NULL,
        phone VARCHAR(20) NOT NULL DEFAULT '',
        address VARCHAR(255) NOT NULL DEFAULT '',
        deleted TINYINT(1) NOT NULL DEFAULT 0,
        created_at DATETIME NOT NULL,
        KEY idx_user (user_id, deleted))$E");

    add_col('lk_parties', 'business_id', 'INT UNSIGNED NOT NULL DEFAULT 0 AFTER user_id');
    add_col('lk_parties', 'address', "VARCHAR(255) NOT NULL DEFAULT ''");
    add_col('lk_parties', 'due_date', 'DATE NULL');
    add_idx('lk_parties', 'idx_biz', 'business_id, deleted');
    add_col('lk_entries', 'bill_id', 'INT UNSIGNED NULL');
    add_col('lk_cash', 'business_id', 'INT UNSIGNED NOT NULL DEFAULT 0 AFTER user_id');
    add_col('lk_cash', 'bill_id', 'INT UNSIGNED NULL');
    add_idx('lk_cash', 'idx_biz_date', 'business_id, entry_date');

    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_items (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        business_id INT UNSIGNED NOT NULL,
        name VARCHAR(100) NOT NULL,
        unit VARCHAR(20) NOT NULL DEFAULT 'pcs',
        sale_price DECIMAL(14,2) NOT NULL DEFAULT 0,
        cost_price DECIMAL(14,2) NOT NULL DEFAULT 0,
        qty DECIMAL(14,3) NOT NULL DEFAULT 0,
        low_stock DECIMAL(14,3) NOT NULL DEFAULT 0,
        deleted TINYINT(1) NOT NULL DEFAULT 0,
        created_at DATETIME NOT NULL,
        KEY idx_biz (business_id, deleted))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_stock_moves (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        item_id INT UNSIGNED NOT NULL,
        kind ENUM('in','out') NOT NULL,
        qty DECIMAL(14,3) NOT NULL,
        price DECIMAL(14,2) NOT NULL DEFAULT 0,
        note VARCHAR(255) NOT NULL DEFAULT '',
        move_date DATE NOT NULL,
        bill_id INT UNSIGNED NULL,
        created_at DATETIME NOT NULL,
        KEY idx_item (item_id, move_date),
        KEY idx_bill (bill_id))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_bills (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        business_id INT UNSIGNED NOT NULL,
        bill_no INT UNSIGNED NOT NULL,
        party_id INT UNSIGNED NULL,
        customer_name VARCHAR(100) NOT NULL DEFAULT '',
        customer_phone VARCHAR(20) NOT NULL DEFAULT '',
        bill_date DATE NOT NULL,
        subtotal DECIMAL(14,2) NOT NULL,
        discount DECIMAL(14,2) NOT NULL DEFAULT 0,
        total DECIMAL(14,2) NOT NULL,
        paid DECIMAL(14,2) NOT NULL DEFAULT 0,
        note VARCHAR(255) NOT NULL DEFAULT '',
        created_at DATETIME NOT NULL,
        KEY idx_biz_date (business_id, bill_date))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_bill_lines (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        bill_id INT UNSIGNED NOT NULL,
        item_id INT UNSIGNED NULL,
        name VARCHAR(100) NOT NULL,
        qty DECIMAL(14,3) NOT NULL,
        price DECIMAL(14,2) NOT NULL,
        amount DECIMAL(14,2) NOT NULL,
        KEY idx_bill (bill_id))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_staff (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        user_id INT UNSIGNED NOT NULL,
        business_id INT UNSIGNED NOT NULL,
        name VARCHAR(100) NOT NULL,
        phone VARCHAR(20) NOT NULL DEFAULT '',
        salary DECIMAL(14,2) NOT NULL DEFAULT 0,
        salary_type ENUM('monthly','daily') NOT NULL DEFAULT 'monthly',
        joined DATE NULL,
        deleted TINYINT(1) NOT NULL DEFAULT 0,
        created_at DATETIME NOT NULL,
        KEY idx_biz (business_id, deleted))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_attendance (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        staff_id INT UNSIGNED NOT NULL,
        att_date DATE NOT NULL,
        status ENUM('P','A','H','L') NOT NULL,
        UNIQUE KEY uq_day (staff_id, att_date))$E");
    $pdo->exec("CREATE TABLE IF NOT EXISTS lk_staff_pay (
        id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
        staff_id INT UNSIGNED NOT NULL,
        kind ENUM('salary','advance','bonus') NOT NULL DEFAULT 'salary',
        amount DECIMAL(14,2) NOT NULL,
        note VARCHAR(255) NOT NULL DEFAULT '',
        pay_date DATE NOT NULL,
        cash_id INT UNSIGNED NULL,
        created_at DATETIME NOT NULL,
        KEY idx_staff (staff_id, pay_date))$E");

    // Give every existing user a business and move their old rows into it.
    foreach (qall('SELECT id, business FROM lk_users') as $u) {
        $b = q1('SELECT id FROM lk_businesses WHERE user_id = ? AND deleted = 0 ORDER BY id LIMIT 1', array($u['id']));
        if ($b) { $bid = (int)$b['id']; }
        else {
            q('INSERT INTO lk_businesses (user_id, name, created_at) VALUES (?, ?, NOW())', array($u['id'], $u['business'] !== '' ? $u['business'] : 'My business'));
            $bid = last_id();
        }
        q('UPDATE lk_parties SET business_id = ? WHERE user_id = ? AND business_id = 0', array($bid, $u['id']));
        q('UPDATE lk_cash SET business_id = ? WHERE user_id = ? AND business_id = 0', array($bid, $u['id']));
    }

    q("REPLACE INTO lk_meta (k, v) VALUES ('schema', ?)", array((string)SCHEMA_VERSION));
}
