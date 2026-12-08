<?php
// Accounts, sign-in and businesses.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

function r_ping($in) { out(array('version' => SCHEMA_VERSION, 'registration' => REGISTRATION_OPEN)); }

function need_password($in, $key) {
    $p = field($in, $key);
    $p = is_string($p) ? $p : '';
    if (strlen($p) < 8) fail('Password must be at least 8 characters.');
    if (strlen($p) > 200) fail('Password is too long.');
    return $p;
}

function r_register($in) {
    if (!REGISTRATION_OPEN) fail('Sign-up is closed.', 403);
    $name = clean(field($in, 'name'), 100);
    $biz = clean(field($in, 'business'), 120);
    $phone = norm_phone(field($in, 'phone'));
    if ($name === '') fail('Please enter your name.');
    if (strlen($phone) < 10 || strlen($phone) > 15) fail('Enter a valid phone number.');
    $pass = need_password($in, 'password');
    if (q1('SELECT id FROM lk_users WHERE phone = ?', array($phone))) fail('This phone number is already registered.', 409);
    q('INSERT INTO lk_users (name, business, phone, password_hash, created_at) VALUES (?, ?, ?, ?, NOW())',
        array($name, $biz, $phone, password_hash($pass, PASSWORD_DEFAULT)));
    $uid = last_id();
    q('INSERT INTO lk_businesses (user_id, name, phone, created_at) VALUES (?, ?, ?, NOW())', array($uid, $biz !== '' ? $biz : 'My business', $phone));
    out(array_merge(array('token' => new_token($uid)), user_payload($uid)));
}

function r_login($in) {
    $phone = norm_phone(field($in, 'phone'));
    $pass = field($in, 'password');
    $pass = is_string($pass) ? $pass : '';
    $u = q1('SELECT id, password_hash, locked_until FROM lk_users WHERE phone = ?', array($phone));
    if ($u && $u['locked_until'] && strtotime($u['locked_until']) > time()) fail('Too many wrong attempts. Try again in 15 minutes.', 429);
    if (!$u || !password_verify($pass, $u['password_hash'])) {
        // MySQL evaluates these left to right, so locked_until sees the new fail_count.
        if ($u) q('UPDATE lk_users SET fail_count = fail_count + 1, locked_until = IF(fail_count >= 5, DATE_ADD(NOW(), INTERVAL 15 MINUTE), NULL) WHERE id = ?', array($u['id']));
        fail('Wrong phone number or password.', 401);
    }
    q('UPDATE lk_users SET fail_count = 0, locked_until = NULL WHERE id = ?', array($u['id']));
    out(array_merge(array('token' => new_token((int)$u['id'])), user_payload((int)$u['id'])));
}

function r_logout($in) {
    $t = req_token();
    if ($t !== '') q('DELETE FROM lk_tokens WHERE token_hash = ?', array(hash('sha256', $t)));
    out(array());
}

function r_logout_all($in) {
    $u = authed();
    q('DELETE FROM lk_tokens WHERE user_id = ?', array($u['id']));
    out(array());
}

function r_me($in) {
    $u = authed();
    out(user_payload($u['id']));
}

function r_profile_update($in) {
    $u = authed();
    $name = clean(field($in, 'name'), 100);
    if ($name === '') fail('Please enter your name.');
    q('UPDATE lk_users SET name = ? WHERE id = ?', array($name, $u['id']));
    out(user_payload($u['id']));
}

function r_password_change($in) {
    $u = authed();
    $row = q1('SELECT password_hash FROM lk_users WHERE id = ?', array($u['id']));
    $old = field($in, 'old_password');
    if (!is_string($old) || !password_verify($old, $row['password_hash'])) fail('Your current password is wrong.', 403);
    $new = need_password($in, 'new_password');
    q('UPDATE lk_users SET password_hash = ? WHERE id = ?', array(password_hash($new, PASSWORD_DEFAULT), $u['id']));
    // Sign out every other phone, keep this one.
    q('DELETE FROM lk_tokens WHERE user_id = ? AND token_hash <> ?', array($u['id'], hash('sha256', req_token())));
    out(array());
}

function biz_input($in) {
    $name = clean(field($in, 'name'), 120);
    if ($name === '') fail('Please enter a business name.');
    return array($name, opt_phone(field($in, 'phone')), clean(field($in, 'address'), 255));
}

function r_biz_add($in) {
    $u = authed();
    list($name, $phone, $addr) = biz_input($in);
    $n = q1('SELECT COUNT(*) AS c FROM lk_businesses WHERE user_id = ? AND deleted = 0', array($u['id']));
    if ((int)$n['c'] >= 20) fail('You can have up to 20 businesses.');
    q('INSERT INTO lk_businesses (user_id, name, phone, address, created_at) VALUES (?, ?, ?, ?, NOW())', array($u['id'], $name, $phone, $addr));
    $id = last_id();
    out(array_merge(array('id' => $id), user_payload($u['id'])));
}

function r_biz_update($in) {
    $u = authed();
    $id = (int)field($in, 'id');
    if (!q1('SELECT id FROM lk_businesses WHERE id = ? AND user_id = ? AND deleted = 0', array($id, $u['id']))) fail('Business not found.', 404);
    list($name, $phone, $addr) = biz_input($in);
    q('UPDATE lk_businesses SET name = ?, phone = ?, address = ? WHERE id = ? AND user_id = ?', array($name, $phone, $addr, $id, $u['id']));
    out(user_payload($u['id']));
}

function r_biz_delete($in) {
    $u = authed();
    $id = (int)field($in, 'id');
    if (!q1('SELECT id FROM lk_businesses WHERE id = ? AND user_id = ? AND deleted = 0', array($id, $u['id']))) fail('Business not found.', 404);
    $n = q1('SELECT COUNT(*) AS c FROM lk_businesses WHERE user_id = ? AND deleted = 0', array($u['id']));
    if ((int)$n['c'] <= 1) fail('You need at least one business.');
    q('UPDATE lk_businesses SET deleted = 1 WHERE id = ? AND user_id = ?', array($id, $u['id']));
    out(user_payload($u['id']));
}
