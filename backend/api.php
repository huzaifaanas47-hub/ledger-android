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


function need_amount($v) {
    if (!is_numeric($v) || (float)$v <= 0 || (float)$v >= 100000000000) fail('Enter a valid amount.');
    return round((float)$v, 2);
}
function need_date($v) {
    $d = is_string($v) ? DateTime::createFromFormat('Y-m-d', $v) : false;
    if (!$d || $d->format('Y-m-d') !== $v) fail('Date must look like 2026-12-31.');
    return $v;
}
// ?from=YYYY-MM-DD&to=YYYY-MM-DD, defaults to the current month.
function date_range() {
    $from = isset($_GET['from']) && $_GET['from'] !== '' ? $_GET['from'] : date('Y-m-01');
    $to = isset($_GET['to']) && $_GET['to'] !== '' ? $_GET['to'] : date('Y-m-t');
    return array(need_date($from), need_date($to));
}
function party_input($in) {
    $name = clean(field($in, 'name'), 100);
    $phone = norm_phone(field($in, 'phone'));
    $type = field($in, 'type') === 'supplier' ? 'supplier' : 'customer';
    if ($name === '') fail('Please enter a name.');
    if ($phone !== '' && (strlen($phone) < 10 || strlen($phone) > 15)) fail('Enter a valid phone number or leave it empty.');
    return array($name, $phone, $type);
}
function party_list($uid) {
    $st = db()->prepare("SELECT p.id, p.name, p.phone, p.type,
            COALESCE(SUM(CASE e.kind WHEN 'gave' THEN e.amount WHEN 'got' THEN -e.amount END), 0) AS balance
        FROM lk_parties p LEFT JOIN lk_entries e ON e.party_id = p.id
        WHERE p.user_id = ? AND p.deleted = 0
        GROUP BY p.id, p.name, p.phone, p.type
        ORDER BY p.name");
    $st->execute(array($uid));
    $list = array();
    foreach ($st->fetchAll() as $row) {
        $list[] = array('id' => (int)$row['id'], 'name' => $row['name'], 'phone' => $row['phone'], 'type' => $row['type'], 'balance' => (float)$row['balance']);
    }
    return $list;
}
function cash_input($in) {
    $kind = field($in, 'kind');
    if ($kind !== 'in' && $kind !== 'out') fail('Invalid type.');
    $cat = clean(field($in, 'category'), 40);
    $mode = field($in, 'mode') === 'online' ? 'online' : 'cash';
    $account = $mode === 'online' ? clean(field($in, 'account'), 60) : '';
    return array($kind, $cat === '' ? 'General' : $cat, need_amount(field($in, 'amount')), clean(field($in, 'note'), 255), $mode, $account, need_date(field($in, 'date')));
}

$r = isset($_GET['r']) ? $_GET['r'] : '';
$in = json_decode(file_get_contents('php://input'), true);
if (!is_array($in)) $in = array();
$readOnly = array('parties', 'entries', 'me', 'cash_list', 'report');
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
    out(array('parties' => party_list($u['id'])));

case 'party_add':
    $u = authed();
    list($name, $phone, $type) = party_input($in);
    $st = db()->prepare('INSERT INTO lk_parties (user_id, name, phone, type, created_at) VALUES (?, ?, ?, ?, NOW())');
    $st->execute(array($u['id'], $name, $phone, $type));
    out(array('id' => (int)db()->lastInsertId()));

case 'party_update':
    $u = authed();
    $p = own_party($u['id'], field($in, 'id'));
    list($name, $phone, $type) = party_input($in);
    db()->prepare('UPDATE lk_parties SET name = ?, phone = ?, type = ? WHERE id = ? AND user_id = ?')->execute(array($name, $phone, $type, $p['id'], $u['id']));
    out(array());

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
    $amount = need_amount(field($in, 'amount'));
    $date = need_date(field($in, 'date'));
    $note = clean(field($in, 'note'), 255);
    $st = db()->prepare('INSERT INTO lk_entries (user_id, party_id, kind, amount, note, entry_date, created_at) VALUES (?, ?, ?, ?, ?, ?, NOW())');
    $st->execute(array($u['id'], $p['id'], $kind, $amount, $note, $date));
    out(array('id' => (int)db()->lastInsertId()));

case 'entry_update':
    $u = authed();
    $kind = field($in, 'kind');
    if ($kind !== 'gave' && $kind !== 'got') fail('Invalid entry type.');
    $amount = need_amount(field($in, 'amount'));
    $date = need_date(field($in, 'date'));
    $note = clean(field($in, 'note'), 255);
    $st = db()->prepare('SELECT id FROM lk_entries WHERE id = ? AND user_id = ?');
    $st->execute(array((int)field($in, 'id'), $u['id']));
    if (!$st->fetch()) fail('Entry not found.', 404);
    db()->prepare('UPDATE lk_entries SET kind = ?, amount = ?, note = ?, entry_date = ? WHERE id = ? AND user_id = ?')
        ->execute(array($kind, $amount, $note, $date, (int)field($in, 'id'), $u['id']));
    out(array());

case 'entry_delete':
    $u = authed();
    $st = db()->prepare('DELETE FROM lk_entries WHERE id = ? AND user_id = ?');
    $st->execute(array((int)field($in, 'id'), $u['id']));
    out(array());

case 'cash_add':
    $u = authed();
    list($kind, $cat, $amount, $note, $mode, $account, $date) = cash_input($in);
    $st = db()->prepare('INSERT INTO lk_cash (user_id, kind, category, amount, note, mode, account, entry_date, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())');
    $st->execute(array($u['id'], $kind, $cat, $amount, $note, $mode, $account, $date));
    out(array('id' => (int)db()->lastInsertId()));

case 'cash_update':
    $u = authed();
    list($kind, $cat, $amount, $note, $mode, $account, $date) = cash_input($in);
    $st = db()->prepare('SELECT id FROM lk_cash WHERE id = ? AND user_id = ?');
    $st->execute(array((int)field($in, 'id'), $u['id']));
    if (!$st->fetch()) fail('Entry not found.', 404);
    db()->prepare('UPDATE lk_cash SET kind = ?, category = ?, amount = ?, note = ?, mode = ?, account = ?, entry_date = ? WHERE id = ? AND user_id = ?')
        ->execute(array($kind, $cat, $amount, $note, $mode, $account, $date, (int)field($in, 'id'), $u['id']));
    out(array());

case 'cash_delete':
    $u = authed();
    db()->prepare('DELETE FROM lk_cash WHERE id = ? AND user_id = ?')->execute(array((int)field($in, 'id'), $u['id']));
    out(array());

case 'cash_list':
    $u = authed();
    list($from, $to) = date_range();
    $st = db()->prepare('SELECT id, kind, category, amount, note, mode, account, entry_date FROM lk_cash WHERE user_id = ? AND entry_date BETWEEN ? AND ? ORDER BY entry_date DESC, id DESC LIMIT 2000');
    $st->execute(array($u['id'], $from, $to));
    $list = array(); $in_total = 0.0; $out_total = 0.0;
    foreach ($st->fetchAll() as $row) {
        $a = (float)$row['amount'];
        if ($row['kind'] === 'in') $in_total += $a; else $out_total += $a;
        $list[] = array('id' => (int)$row['id'], 'kind' => $row['kind'], 'category' => $row['category'], 'amount' => $a,
            'note' => $row['note'], 'mode' => $row['mode'], 'account' => $row['account'], 'date' => $row['entry_date']);
    }
    out(array('from' => $from, 'to' => $to, 'items' => $list, 'total_in' => round($in_total, 2), 'total_out' => round($out_total, 2), 'net' => round($in_total - $out_total, 2)));

case 'report':
    $u = authed();
    list($from, $to) = date_range();
    $st = db()->prepare('SELECT kind, category, SUM(amount) AS total FROM lk_cash WHERE user_id = ? AND entry_date BETWEEN ? AND ? GROUP BY kind, category ORDER BY total DESC');
    $st->execute(array($u['id'], $from, $to));
    $cats = array('in' => array(), 'out' => array()); $tin = 0.0; $tout = 0.0;
    foreach ($st->fetchAll() as $row) {
        $t = (float)$row['total'];
        $cats[$row['kind']][] = array('category' => $row['category'], 'total' => round($t, 2));
        if ($row['kind'] === 'in') $tin += $t; else $tout += $t;
    }
    $toGet = 0.0; $toGive = 0.0;
    foreach (party_list($u['id']) as $p) { if ($p['balance'] > 0) $toGet += $p['balance']; else $toGive -= $p['balance']; }
    out(array('from' => $from, 'to' => $to, 'total_in' => round($tin, 2), 'total_out' => round($tout, 2), 'net' => round($tin - $tout, 2),
        'income_by_category' => $cats['in'], 'expense_by_category' => $cats['out'],
        'khata_to_get' => round($toGet, 2), 'khata_to_give' => round($toGive, 2)));

default:
    fail('Unknown request.', 404);
}
