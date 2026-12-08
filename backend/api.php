<?php
// Ledger API (works on PHP 7.0+). Call it as api.php?r=<route>.
// The sign-in token travels in the X-Token header (shared hosting often strips "Authorization").
require __DIR__ . '/config.php';

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');

function out($data, $code = 200) {
    http_response_code($code);
    $data['ok'] = ($code >= 200 && $code < 300);
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
function fail($msg, $code = 400) { out(array('error' => $msg), $code); }

set_exception_handler(function ($e) {
    error_log('Ledger API: ' . $e->getMessage());
    fail('Server error. Please try again.', 500);
});

function db() {
    static $pdo = null;
    if ($pdo === null) {
        $pdo = new PDO('mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=utf8mb4', DB_USER, DB_PASS, array(
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        ));
    }
    return $pdo;
}

function clean($v, $max) {
    $v = is_string($v) ? trim($v) : '';
    return function_exists('mb_substr') ? mb_substr($v, 0, $max, 'UTF-8') : substr($v, 0, $max);
}
function field($arr, $key) { return isset($arr[$key]) ? $arr[$key] : ''; }

// Pakistani numbers: 0300... becomes 92300... so the same person always matches.
function norm_phone($v) {
    $d = preg_replace('/\D+/', '', is_string($v) ? $v : '');
    if (strlen($d) === 11 && $d[0] === '0') $d = '92' . substr($d, 1);
    return $d;
}

function new_token($uid) {
    $t = bin2hex(random_bytes(32));
    $st = db()->prepare('INSERT INTO lk_tokens (user_id, token_hash, created_at) VALUES (?, ?, NOW())');
    $st->execute(array($uid, hash('sha256', $t)));
    return $t;
}

function authed() {
    $t = isset($_SERVER['HTTP_X_TOKEN']) ? trim($_SERVER['HTTP_X_TOKEN']) : '';
    if (strlen($t) < 32) fail('Please sign in again.', 401);
    $st = db()->prepare('SELECT u.id, u.name, u.business FROM lk_tokens t JOIN lk_users u ON u.id = t.user_id WHERE t.token_hash = ?');
    $st->execute(array(hash('sha256', $t)));
    $u = $st->fetch();
    if (!$u) fail('Please sign in again.', 401);
    return $u;
}

function own_party($uid, $pid) {
    $st = db()->prepare('SELECT id, name, phone, type FROM lk_parties WHERE id = ? AND user_id = ? AND deleted = 0');
    $st->execute(array((int)$pid, $uid));
    $p = $st->fetch();
    if (!$p) fail('Party not found.', 404);
    return $p;
}

function party_balance($pid) {
    $st = db()->prepare("SELECT COALESCE(SUM(CASE kind WHEN 'gave' THEN amount ELSE -amount END), 0) AS b FROM lk_entries WHERE party_id = ?");
    $st->execute(array($pid));
    $r = $st->fetch();
    return (float)$r['b'];
}

$r = isset($_GET['r']) ? $_GET['r'] : '';
$in = json_decode(file_get_contents('php://input'), true);
if (!is_array($in)) $in = array();
$readOnly = array('parties', 'entries', 'me');
if (!in_array($r, $readOnly, true) && $_SERVER['REQUEST_METHOD'] !== 'POST') fail('Use POST.', 405);

switch ($r) {

case 'register':
    if (!REGISTRATION_OPEN) fail('Sign-up is closed.', 403);
    $name = clean(field($in, 'name'), 100);
    $biz = clean(field($in, 'business'), 120);
    $phone = norm_phone(field($in, 'phone'));
    $pass = is_string(field($in, 'password')) ? field($in, 'password') : '';
    if ($name === '') fail('Please enter your name.');
    if (strlen($phone) < 10 || strlen($phone) > 15) fail('Enter a valid phone number.');
    if (strlen($pass) < 8) fail('Password must be at least 8 characters.');
    $st = db()->prepare('SELECT id FROM lk_users WHERE phone = ?');
    $st->execute(array($phone));
    if ($st->fetch()) fail('This phone number is already registered.', 409);
    $st = db()->prepare('INSERT INTO lk_users (name, business, phone, password_hash, created_at) VALUES (?, ?, ?, ?, NOW())');
    $st->execute(array($name, $biz, $phone, password_hash($pass, PASSWORD_DEFAULT)));
    $uid = (int)db()->lastInsertId();
    out(array('token' => new_token($uid), 'user' => array('name' => $name, 'business' => $biz)));

case 'login':
    $phone = norm_phone(field($in, 'phone'));
    $pass = is_string(field($in, 'password')) ? field($in, 'password') : '';
    $st = db()->prepare('SELECT id, name, business, password_hash, locked_until FROM lk_users WHERE phone = ?');
    $st->execute(array($phone));
    $u = $st->fetch();
    if ($u && $u['locked_until'] && strtotime($u['locked_until']) > time()) fail('Too many wrong attempts. Try again in 15 minutes.', 429);
    if (!$u || !password_verify($pass, $u['password_hash'])) {
        if ($u) {
            // MySQL evaluates these left to right, so locked_until sees the new fail_count.
            db()->prepare('UPDATE lk_users SET fail_count = fail_count + 1, locked_until = IF(fail_count >= 5, DATE_ADD(NOW(), INTERVAL 15 MINUTE), NULL) WHERE id = ?')->execute(array($u['id']));
        }
        fail('Wrong phone number or password.', 401);
    }
    db()->prepare('UPDATE lk_users SET fail_count = 0, locked_until = NULL WHERE id = ?')->execute(array($u['id']));
    out(array('token' => new_token((int)$u['id']), 'user' => array('name' => $u['name'], 'business' => $u['business'])));

case 'logout':
    $t = isset($_SERVER['HTTP_X_TOKEN']) ? trim($_SERVER['HTTP_X_TOKEN']) : '';
    if ($t !== '') db()->prepare('DELETE FROM lk_tokens WHERE token_hash = ?')->execute(array(hash('sha256', $t)));
    out(array());

case 'me':
    $u = authed();
    out(array('user' => array('name' => $u['name'], 'business' => $u['business'])));

case 'parties':
    $u = authed();
    $st = db()->prepare("SELECT p.id, p.name, p.phone, p.type,
            COALESCE(SUM(CASE e.kind WHEN 'gave' THEN e.amount WHEN 'got' THEN -e.amount END), 0) AS balance
        FROM lk_parties p LEFT JOIN lk_entries e ON e.party_id = p.id
        WHERE p.user_id = ? AND p.deleted = 0
        GROUP BY p.id, p.name, p.phone, p.type
        ORDER BY p.name");
    $st->execute(array($u['id']));
    $list = array();
    foreach ($st->fetchAll() as $row) {
        $list[] = array('id' => (int)$row['id'], 'name' => $row['name'], 'phone' => $row['phone'], 'type' => $row['type'], 'balance' => (float)$row['balance']);
    }
    out(array('parties' => $list));

case 'party_add':
    $u = authed();
    $name = clean(field($in, 'name'), 100);
    $phone = norm_phone(field($in, 'phone'));
    $type = field($in, 'type') === 'supplier' ? 'supplier' : 'customer';
    if ($name === '') fail('Please enter a name.');
    if ($phone !== '' && (strlen($phone) < 10 || strlen($phone) > 15)) fail('Enter a valid phone number or leave it empty.');
    $st = db()->prepare('INSERT INTO lk_parties (user_id, name, phone, type, created_at) VALUES (?, ?, ?, ?, NOW())');
    $st->execute(array($u['id'], $name, $phone, $type));
    out(array('id' => (int)db()->lastInsertId()));

case 'party_delete':
    $u = authed();
    $p = own_party($u['id'], field($in, 'id'));
    db()->prepare('UPDATE lk_parties SET deleted = 1 WHERE id = ? AND user_id = ?')->execute(array($p['id'], $u['id']));
    out(array());

case 'entries':
    $u = authed();
    $p = own_party($u['id'], isset($_GET['party_id']) ? $_GET['party_id'] : 0);
    $st = db()->prepare('SELECT id, kind, amount, note, entry_date FROM lk_entries WHERE party_id = ? AND user_id = ? ORDER BY entry_date DESC, id DESC LIMIT 1000');
    $st->execute(array($p['id'], $u['id']));
    $list = array();
    foreach ($st->fetchAll() as $row) {
        $list[] = array('id' => (int)$row['id'], 'kind' => $row['kind'], 'amount' => (float)$row['amount'], 'note' => $row['note'], 'date' => $row['entry_date']);
    }
    out(array('entries' => $list, 'balance' => party_balance($p['id'])));

case 'entry_add':
    $u = authed();
    $p = own_party($u['id'], field($in, 'party_id'));
    $kind = field($in, 'kind');
    if ($kind !== 'gave' && $kind !== 'got') fail('Invalid entry type.');
    $amount = field($in, 'amount');
    if (!is_numeric($amount) || (float)$amount <= 0 || (float)$amount >= 100000000000) fail('Enter a valid amount.');
    $date = field($in, 'date');
    $d = is_string($date) ? DateTime::createFromFormat('Y-m-d', $date) : false;
    if (!$d || $d->format('Y-m-d') !== $date) fail('Date must look like 2026-12-31.');
    $note = clean(field($in, 'note'), 255);
    $st = db()->prepare('INSERT INTO lk_entries (user_id, party_id, kind, amount, note, entry_date, created_at) VALUES (?, ?, ?, ?, ?, ?, NOW())');
    $st->execute(array($u['id'], $p['id'], $kind, round((float)$amount, 2), $note, $date));
    out(array('id' => (int)db()->lastInsertId()));

case 'entry_delete':
    $u = authed();
    $st = db()->prepare('DELETE FROM lk_entries WHERE id = ? AND user_id = ?');
    $st->execute(array((int)field($in, 'id'), $u['id']));
    out(array());

default:
    fail('Unknown request.', 404);
}
