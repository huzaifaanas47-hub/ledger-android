<?php
// Customers and suppliers (khata) and their gave/got entries.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

function party_input($in) {
    $name = clean(field($in, 'name'), 100);
    if ($name === '') fail('Please enter a name.');
    $type = field($in, 'type') === 'supplier' ? 'supplier' : 'customer';
    return array($name, opt_phone(field($in, 'phone')), $type, clean(field($in, 'address'), 255), opt_date(field($in, 'due_date', '')));
}

function party_rows($u) {
    $rows = qall("SELECT p.id, p.name, p.phone, p.type, p.address, p.due_date,
            COALESCE(SUM(CASE e.kind WHEN 'gave' THEN e.amount WHEN 'got' THEN -e.amount END), 0) AS balance,
            MAX(e.entry_date) AS last_date
        FROM lk_parties p LEFT JOIN lk_entries e ON e.party_id = p.id
        WHERE p.user_id = ? AND p.business_id = ? AND p.deleted = 0
        GROUP BY p.id, p.name, p.phone, p.type, p.address, p.due_date
        ORDER BY COALESCE(MAX(e.created_at), p.created_at) DESC", array($u['id'], $u['biz']));
    $list = array();
    foreach ($rows as $r) {
        $list[] = array('id' => (int)$r['id'], 'name' => $r['name'], 'phone' => $r['phone'], 'type' => $r['type'],
            'address' => $r['address'], 'due_date' => $r['due_date'] ? $r['due_date'] : '',
            'balance' => money_r($r['balance']), 'last_date' => $r['last_date'] ? $r['last_date'] : '');
    }
    return $list;
}

function r_parties($in) {
    $u = authed();
    $list = party_rows($u);
    $get = 0.0; $give = 0.0;
    foreach ($list as $p) { if ($p['balance'] > 0) $get += $p['balance']; else $give -= $p['balance']; }
    out(array('parties' => $list, 'to_get' => money_r($get), 'to_give' => money_r($give)));
}

function r_party_add($in) {
    $u = authed();
    list($name, $phone, $type, $addr, $due) = party_input($in);
    q('INSERT INTO lk_parties (user_id, business_id, name, phone, type, address, due_date, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $u['biz'], $name, $phone, $type, $addr, $due));
    $id = last_id();
    // Optional opening balance: positive means they owe you.
    $open = field($in, 'opening', '');
    if ($open !== '' && is_numeric($open) && (float)$open != 0) {
        $kind = (float)$open > 0 ? 'gave' : 'got';
        q('INSERT INTO lk_entries (user_id, party_id, kind, amount, note, entry_date, created_at) VALUES (?, ?, ?, ?, ?, CURDATE(), NOW())',
            array($u['id'], $id, $kind, need_amount(abs((float)$open)), 'Opening balance'));
    }
    out(array('id' => $id));
}

function r_party_update($in) {
    $u = authed();
    $p = own_party($u, field($in, 'id'));
    list($name, $phone, $type, $addr, $due) = party_input($in);
    q('UPDATE lk_parties SET name = ?, phone = ?, type = ?, address = ?, due_date = ? WHERE id = ? AND user_id = ?',
        array($name, $phone, $type, $addr, $due, $p['id'], $u['id']));
    out(array());
}

function r_party_delete($in) {
    $u = authed();
    $p = own_party($u, field($in, 'id'));
    q('UPDATE lk_parties SET deleted = 1 WHERE id = ? AND user_id = ?', array($p['id'], $u['id']));
    out(array());
}

function r_entries($in) {
    $u = authed();
    $p = own_party($u, gparam('party_id', 0));
    $rows = qall('SELECT id, kind, amount, note, entry_date, bill_id FROM lk_entries WHERE party_id = ? AND user_id = ? ORDER BY entry_date ASC, id ASC', array($p['id'], $u['id']));
    // Running balance oldest to newest, returned newest first.
    $run = 0.0; $list = array();
    foreach ($rows as $r) {
        $a = (float)$r['amount'];
        $run += $r['kind'] === 'gave' ? $a : -$a;
        $list[] = array('id' => (int)$r['id'], 'kind' => $r['kind'], 'amount' => money_r($a), 'note' => $r['note'],
            'date' => $r['entry_date'], 'bill_id' => $r['bill_id'] ? (int)$r['bill_id'] : 0, 'running' => money_r($run));
    }
    $p['due_date'] = $p['due_date'] ? $p['due_date'] : '';
    out(array('party' => $p, 'entries' => array_reverse($list), 'balance' => money_r($run)));
}

function entry_input($in) {
    $kind = field($in, 'kind');
    if ($kind !== 'gave' && $kind !== 'got') fail('Invalid entry type.');
    return array($kind, need_amount(field($in, 'amount')), clean(field($in, 'note'), 255), need_date(field($in, 'date')));
}

function r_entry_add($in) {
    $u = authed();
    $p = own_party($u, field($in, 'party_id'));
    list($kind, $amount, $note, $date) = entry_input($in);
    q('INSERT INTO lk_entries (user_id, party_id, kind, amount, note, entry_date, created_at) VALUES (?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $p['id'], $kind, $amount, $note, $date));
    $id = last_id();
    // Settled? Clear the collection date.
    if (abs(party_balance($p['id'])) < 0.005) q('UPDATE lk_parties SET due_date = NULL WHERE id = ?', array($p['id']));
    out(array('id' => $id, 'balance' => party_balance($p['id'])));
}

function own_entry($u, $id) {
    $e = q1('SELECT e.id, e.party_id FROM lk_entries e JOIN lk_parties p ON p.id = e.party_id
        WHERE e.id = ? AND e.user_id = ? AND p.business_id = ?', array((int)$id, $u['id'], $u['biz']));
    if (!$e) fail('Entry not found.', 404);
    return $e;
}

function r_entry_update($in) {
    $u = authed();
    $e = own_entry($u, field($in, 'id'));
    list($kind, $amount, $note, $date) = entry_input($in);
    q('UPDATE lk_entries SET kind = ?, amount = ?, note = ?, entry_date = ? WHERE id = ? AND user_id = ?',
        array($kind, $amount, $note, $date, $e['id'], $u['id']));
    out(array('balance' => party_balance($e['party_id'])));
}

function r_entry_delete($in) {
    $u = authed();
    $e = own_entry($u, field($in, 'id'));
    q('DELETE FROM lk_entries WHERE id = ? AND user_id = ?', array($e['id'], $u['id']));
    out(array('balance' => party_balance($e['party_id'])));
}
