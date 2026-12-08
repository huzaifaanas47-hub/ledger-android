<?php
// Shared helpers for the Ledger API. Works on PHP 7.0+.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

define('SCHEMA_VERSION', 2);

function out($data, $code = 200) {
    http_response_code($code);
    $data['ok'] = ($code >= 200 && $code < 300);
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
function fail($msg, $code = 400) { out(array('error' => $msg), $code); }

function db() {
    static $pdo = null;
    if ($pdo === null) {
        $pdo = new PDO('mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=utf8mb4', DB_USER, DB_PASS, array(
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ));
    }
    return $pdo;
}
function q($sql, $args = array()) { $st = db()->prepare($sql); $st->execute($args); return $st; }
function q1($sql, $args = array()) { $r = q($sql, $args)->fetch(); return $r ? $r : null; }
function qall($sql, $args = array()) { return q($sql, $args)->fetchAll(); }
function last_id() { return (int)db()->lastInsertId(); }

// ---------- input ----------
function clean($v, $max) {
    $v = is_string($v) || is_numeric($v) ? trim((string)$v) : '';
    return function_exists('mb_substr') ? mb_substr($v, 0, $max, 'UTF-8') : substr($v, 0, $max);
}
function field($arr, $key, $def = '') { return isset($arr[$key]) ? $arr[$key] : $def; }
function gparam($key, $def = '') { return isset($_GET[$key]) ? $_GET[$key] : $def; }

// Pakistani numbers: 0300... becomes 92300... so the same person always matches.
function norm_phone($v) {
    $d = preg_replace('/\D+/', '', is_string($v) || is_numeric($v) ? (string)$v : '');
    if (strlen($d) === 11 && $d[0] === '0') $d = '92' . substr($d, 1);
    return $d;
}
function opt_phone($v) {
    $p = norm_phone($v);
    if ($p !== '' && (strlen($p) < 10 || strlen($p) > 15)) fail('Enter a valid phone number or leave it empty.');
    return $p;
}
function need_amount($v, $allowZero = false) {
    if (!is_numeric($v)) fail('Enter a valid amount.');
    $f = (float)$v;
    if ($f < 0 || (!$allowZero && $f == 0) || $f >= 100000000000) fail('Enter a valid amount.');
    return round($f, 2);
}
function need_qty($v) {
    if (!is_numeric($v) || (float)$v <= 0 || (float)$v >= 1000000000) fail('Enter a valid quantity.');
    return round((float)$v, 3);
}
function is_date($v) {
    $d = is_string($v) ? DateTime::createFromFormat('Y-m-d', $v) : false;
    return $d && $d->format('Y-m-d') === $v;
}
function need_date($v) {
    if (!is_date($v)) fail('Date must look like 2026-12-31.');
    return $v;
}
function opt_date($v) { return ($v === '' || $v === null) ? null : need_date($v); }
// ?from=YYYY-MM-DD&to=YYYY-MM-DD, defaults to the current month.
function date_range() {
    $from = gparam('from') !== '' ? gparam('from') : date('Y-m-01');
    $to = gparam('to') !== '' ? gparam('to') : date('Y-m-t');
    return array(need_date($from), need_date($to));
}
function money_r($v) { return round((float)$v, 2); }

// ---------- auth ----------
function new_token($uid) {
    $t = bin2hex(random_bytes(32));
    q('INSERT INTO lk_tokens (user_id, token_hash, created_at) VALUES (?, ?, NOW())', array($uid, hash('sha256', $t)));
    return $t;
}
function req_token() { return isset($_SERVER['HTTP_X_TOKEN']) ? trim($_SERVER['HTTP_X_TOKEN']) : ''; }

/** Signed-in user, plus the business picked with the X-Biz header (falls back to the first one). */
function authed() {
    $t = req_token();
    if (strlen($t) < 32) fail('Please sign in again.', 401);
    $u = q1('SELECT u.id, u.name, u.business, u.phone FROM lk_tokens t JOIN lk_users u ON u.id = t.user_id WHERE t.token_hash = ?', array(hash('sha256', $t)));
    if (!$u) fail('Please sign in again.', 401);
    $u['id'] = (int)$u['id'];
    $want = isset($_SERVER['HTTP_X_BIZ']) ? (int)$_SERVER['HTTP_X_BIZ'] : 0;
    $b = null;
    if ($want > 0) $b = q1('SELECT id, name FROM lk_businesses WHERE id = ? AND user_id = ? AND deleted = 0', array($want, $u['id']));
    if (!$b) $b = q1('SELECT id, name FROM lk_businesses WHERE user_id = ? AND deleted = 0 ORDER BY id LIMIT 1', array($u['id']));
    if (!$b) {
        q('INSERT INTO lk_businesses (user_id, name, created_at) VALUES (?, ?, NOW())', array($u['id'], $u['business'] !== '' ? $u['business'] : 'My business'));
        $b = array('id' => last_id(), 'name' => $u['business']);
    }
    $u['biz'] = (int)$b['id'];
    return $u;
}

function user_payload($uid) {
    $u = q1('SELECT name, business, phone FROM lk_users WHERE id = ?', array($uid));
    $biz = array();
    foreach (qall('SELECT id, name, phone, address FROM lk_businesses WHERE user_id = ? AND deleted = 0 ORDER BY id', array($uid)) as $b) {
        $biz[] = array('id' => (int)$b['id'], 'name' => $b['name'], 'phone' => $b['phone'], 'address' => $b['address']);
    }
    return array('user' => array('name' => $u['name'], 'business' => $u['business'], 'phone' => $u['phone']), 'businesses' => $biz);
}

// ---------- ownership checks ----------
function own_party($u, $pid) {
    $p = q1('SELECT id, name, phone, type, address, due_date FROM lk_parties WHERE id = ? AND user_id = ? AND business_id = ? AND deleted = 0', array((int)$pid, $u['id'], $u['biz']));
    if (!$p) fail('Party not found.', 404);
    $p['id'] = (int)$p['id'];
    return $p;
}
function own_item($u, $id) {
    $it = q1('SELECT * FROM lk_items WHERE id = ? AND user_id = ? AND business_id = ? AND deleted = 0', array((int)$id, $u['id'], $u['biz']));
    if (!$it) fail('Item not found.', 404);
    $it['id'] = (int)$it['id'];
    return $it;
}
function own_staff($u, $id) {
    $s = q1('SELECT * FROM lk_staff WHERE id = ? AND user_id = ? AND business_id = ? AND deleted = 0', array((int)$id, $u['id'], $u['biz']));
    if (!$s) fail('Staff member not found.', 404);
    $s['id'] = (int)$s['id'];
    return $s;
}
function party_balance($pid) {
    $r = q1("SELECT COALESCE(SUM(CASE kind WHEN 'gave' THEN amount ELSE -amount END), 0) AS b FROM lk_entries WHERE party_id = ?", array($pid));
    return money_r($r['b']);
}

// ---------- schema (created and upgraded automatically) ----------
function col_exists($table, $col) {
    return (bool)q1('SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?', array($table, $col));
}
function add_col($table, $col, $def) {
    if (!col_exists($table, $col)) db()->exec("ALTER TABLE `$table` ADD COLUMN `$col` $def");
}
function idx_exists($table, $idx) {
    return (bool)q1('SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?', array($table, $idx));
}
function add_idx($table, $idx, $cols) {
    if (!idx_exists($table, $idx)) db()->exec("ALTER TABLE `$table` ADD INDEX `$idx` ($cols)");
}

function ensure_schema() {
    $pdo = db();
    $v = 0;
    try {
        $r = q1("SELECT v FROM lk_meta WHERE k = 'schema'");
        if ($r) $v = (int)$r['v'];
    } catch (Exception $e) { $v = 0; }
    if ($v >= SCHEMA_VERSION) return;

    $lock = q1("SELECT GET_LOCK('lk_migrate', 20) AS l");
    if (!$lock || (int)$lock['l'] !== 1) fail('Server is busy upgrading. Try again in a minute.', 503);
    require __DIR__ . '/schema.php';
    run_migrations();
    q("SELECT RELEASE_LOCK('lk_migrate')");
}
