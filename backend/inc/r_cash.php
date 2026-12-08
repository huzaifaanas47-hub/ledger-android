<?php
// Cash book and bank book: money in / money out not tied to a party.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

function cash_input($in) {
    $kind = field($in, 'kind');
    if ($kind !== 'in' && $kind !== 'out') fail('Invalid type.');
    $cat = clean(field($in, 'category'), 40);
    $mode = (field($in, 'mode') === 'online' || field($in, 'mode') === 'bank') ? 'online' : 'cash';
    $account = $mode === 'online' ? clean(field($in, 'account'), 60) : '';
    return array($kind, $cat === '' ? 'General' : $cat, need_amount(field($in, 'amount')), clean(field($in, 'note'), 255), $mode, $account, need_date(field($in, 'date')));
}

function cash_row($r) {
    return array('id' => (int)$r['id'], 'kind' => $r['kind'], 'category' => $r['category'], 'amount' => money_r($r['amount']),
        'note' => $r['note'], 'mode' => $r['mode'] === 'online' ? 'bank' : 'cash', 'account' => $r['account'],
        'date' => $r['entry_date'], 'bill_id' => $r['bill_id'] ? (int)$r['bill_id'] : 0);
}

/** All-time balances: cash in hand, and each bank account. */
function cash_balances($u) {
    $rows = qall("SELECT mode, account, SUM(CASE kind WHEN 'in' THEN amount ELSE -amount END) AS bal
        FROM lk_cash WHERE user_id = ? AND business_id = ? GROUP BY mode, account", array($u['id'], $u['biz']));
    $cash = 0.0; $bank = 0.0; $accounts = array();
    foreach ($rows as $r) {
        if ($r['mode'] === 'cash') { $cash += (float)$r['bal']; continue; }
        $bank += (float)$r['bal'];
        $accounts[] = array('account' => $r['account'] !== '' ? $r['account'] : 'Bank', 'balance' => money_r($r['bal']));
    }
    return array('cash_in_hand' => money_r($cash), 'bank_total' => money_r($bank), 'accounts' => $accounts);
}

function r_cash_list($in) {
    $u = authed();
    list($from, $to) = date_range();
    $args = array($u['id'], $u['biz'], $from, $to);
    $extra = '';
    $mode = gparam('mode');
    if ($mode === 'cash') $extra = " AND mode = 'cash'";
    if ($mode === 'bank') $extra = " AND mode = 'online'";
    $rows = qall("SELECT id, kind, category, amount, note, mode, account, entry_date, bill_id FROM lk_cash
        WHERE user_id = ? AND business_id = ? AND entry_date BETWEEN ? AND ?$extra ORDER BY entry_date DESC, id DESC LIMIT 3000", $args);
    $list = array(); $tin = 0.0; $tout = 0.0;
    foreach ($rows as $r) {
        if ($r['kind'] === 'in') $tin += (float)$r['amount']; else $tout += (float)$r['amount'];
        $list[] = cash_row($r);
    }
    out(array_merge(array('from' => $from, 'to' => $to, 'items' => $list, 'total_in' => money_r($tin),
        'total_out' => money_r($tout), 'net' => money_r($tin - $tout)), cash_balances($u)));
}

function r_cash_categories($in) {
    $u = authed();
    $used = array();
    foreach (qall('SELECT kind, category, COUNT(*) AS n FROM lk_cash WHERE user_id = ? AND business_id = ? GROUP BY kind, category ORDER BY n DESC LIMIT 60', array($u['id'], $u['biz'])) as $r) {
        $used[$r['kind']][] = $r['category'];
    }
    $defIn = array('Sales', 'Payment received', 'Investment', 'Other');
    $defOut = array('Purchase', 'Rent', 'Salary', 'Electricity', 'Transport', 'Food', 'Other');
    out(array(
        'in' => array_values(array_unique(array_merge(isset($used['in']) ? $used['in'] : array(), $defIn))),
        'out' => array_values(array_unique(array_merge(isset($used['out']) ? $used['out'] : array(), $defOut))),
    ));
}

function r_cash_add($in) {
    $u = authed();
    list($kind, $cat, $amount, $note, $mode, $account, $date) = cash_input($in);
    q('INSERT INTO lk_cash (user_id, business_id, kind, category, amount, note, mode, account, entry_date, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $u['biz'], $kind, $cat, $amount, $note, $mode, $account, $date));
    out(array('id' => last_id()));
}

function own_cash($u, $id) {
    $c = q1('SELECT id, bill_id FROM lk_cash WHERE id = ? AND user_id = ? AND business_id = ?', array((int)$id, $u['id'], $u['biz']));
    if (!$c) fail('Entry not found.', 404);
    return $c;
}

function r_cash_update($in) {
    $u = authed();
    $c = own_cash($u, field($in, 'id'));
    list($kind, $cat, $amount, $note, $mode, $account, $date) = cash_input($in);
    q('UPDATE lk_cash SET kind = ?, category = ?, amount = ?, note = ?, mode = ?, account = ?, entry_date = ? WHERE id = ? AND user_id = ?',
        array($kind, $cat, $amount, $note, $mode, $account, $date, $c['id'], $u['id']));
    out(array());
}

function r_cash_delete($in) {
    $u = authed();
    $c = own_cash($u, field($in, 'id'));
    q('DELETE FROM lk_cash WHERE id = ? AND user_id = ?', array($c['id'], $u['id']));
    out(array());
}
