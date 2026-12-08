<?php
// Staff book: staff, daily attendance, salary/advance/bonus payments.
// Monthly staff earn their salary minus absent days (half day = half). Daily staff earn per day worked.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

function month_param() {
    $m = gparam('month', date('Y-m'));
    if (!preg_match('/^\d{4}-\d{2}$/', $m) || !is_date($m . '-01')) fail('Month must look like 2026-12.');
    return $m;
}

function staff_summary($s, $month) {
    $from = $month . '-01';
    $dim = (int)date('t', strtotime($from));
    $to = $month . '-' . $dim;
    $c = array('P' => 0, 'A' => 0, 'H' => 0, 'L' => 0);
    foreach (qall('SELECT status, COUNT(*) AS n FROM lk_attendance WHERE staff_id = ? AND att_date BETWEEN ? AND ? GROUP BY status', array($s['id'], $from, $to)) as $r) {
        $c[$r['status']] = (int)$r['n'];
    }
    $salary = (float)$s['salary'];
    if ($s['salary_type'] === 'daily') {
        $earned = $salary * ($c['P'] + $c['L'] + 0.5 * $c['H']);
    } else {
        $earned = max(0, $salary - ($salary / $dim) * ($c['A'] + 0.5 * $c['H']));
    }
    $p = array('salary' => 0.0, 'advance' => 0.0, 'bonus' => 0.0);
    foreach (qall('SELECT kind, SUM(amount) AS t FROM lk_staff_pay WHERE staff_id = ? AND pay_date BETWEEN ? AND ? GROUP BY kind', array($s['id'], $from, $to)) as $r) {
        $p[$r['kind']] = (float)$r['t'];
    }
    $payable = $earned + $p['bonus'] - $p['salary'] - $p['advance'];
    return array('present' => $c['P'], 'absent' => $c['A'], 'half' => $c['H'], 'leave' => $c['L'],
        'earned' => money_r($earned), 'bonus' => money_r($p['bonus']), 'paid' => money_r($p['salary']),
        'advance' => money_r($p['advance']), 'payable' => money_r($payable));
}

function staff_row($s) {
    return array('id' => (int)$s['id'], 'name' => $s['name'], 'phone' => $s['phone'], 'salary' => money_r($s['salary']),
        'salary_type' => $s['salary_type'], 'joined' => $s['joined'] ? $s['joined'] : '');
}

function r_staff($in) {
    $u = authed();
    $month = month_param();
    $list = array(); $total = 0.0;
    $today = date('Y-m-d');
    foreach (qall('SELECT * FROM lk_staff WHERE user_id = ? AND business_id = ? AND deleted = 0 ORDER BY name', array($u['id'], $u['biz'])) as $s) {
        $row = staff_row($s);
        $row['summary'] = staff_summary($s, $month);
        $t = q1('SELECT status FROM lk_attendance WHERE staff_id = ? AND att_date = ?', array($s['id'], $today));
        $row['today'] = $t ? $t['status'] : '';
        $total += $row['summary']['payable'];
        $list[] = $row;
    }
    out(array('month' => $month, 'staff' => $list, 'total_payable' => money_r($total)));
}

function staff_input($in) {
    $name = clean(field($in, 'name'), 100);
    if ($name === '') fail('Please enter a name.');
    $type = field($in, 'salary_type') === 'daily' ? 'daily' : 'monthly';
    return array($name, opt_phone(field($in, 'phone')), need_amount(field($in, 'salary', 0), true), $type, opt_date(field($in, 'joined', '')));
}

function r_staff_add($in) {
    $u = authed();
    list($name, $phone, $salary, $type, $joined) = staff_input($in);
    q('INSERT INTO lk_staff (user_id, business_id, name, phone, salary, salary_type, joined, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $u['biz'], $name, $phone, $salary, $type, $joined));
    out(array('id' => last_id()));
}

function r_staff_update($in) {
    $u = authed();
    $s = own_staff($u, field($in, 'id'));
    list($name, $phone, $salary, $type, $joined) = staff_input($in);
    q('UPDATE lk_staff SET name = ?, phone = ?, salary = ?, salary_type = ?, joined = ? WHERE id = ?', array($name, $phone, $salary, $type, $joined, $s['id']));
    out(array());
}

function r_staff_delete($in) {
    $u = authed();
    $s = own_staff($u, field($in, 'id'));
    q('UPDATE lk_staff SET deleted = 1 WHERE id = ?', array($s['id']));
    out(array());
}

function r_staff_month($in) {
    $u = authed();
    $s = own_staff($u, gparam('staff_id', 0));
    $month = month_param();
    $from = $month . '-01'; $to = date('Y-m-t', strtotime($from));
    $att = array();
    foreach (qall('SELECT att_date, status FROM lk_attendance WHERE staff_id = ? AND att_date BETWEEN ? AND ?', array($s['id'], $from, $to)) as $r) {
        $att[$r['att_date']] = $r['status'];
    }
    $pays = array();
    foreach (qall('SELECT id, kind, amount, note, pay_date FROM lk_staff_pay WHERE staff_id = ? AND pay_date BETWEEN ? AND ? ORDER BY pay_date DESC, id DESC', array($s['id'], $from, $to)) as $r) {
        $pays[] = array('id' => (int)$r['id'], 'kind' => $r['kind'], 'amount' => money_r($r['amount']), 'note' => $r['note'], 'date' => $r['pay_date']);
    }
    out(array('staff' => staff_row($s), 'month' => $month, 'attendance' => (object)$att, 'payments' => $pays, 'summary' => staff_summary($s, $month)));
}

function r_attendance_set($in) {
    $u = authed();
    $s = own_staff($u, field($in, 'staff_id'));
    $date = need_date(field($in, 'date'));
    $st = field($in, 'status');
    if ($st === '' || $st === null) {
        q('DELETE FROM lk_attendance WHERE staff_id = ? AND att_date = ?', array($s['id'], $date));
    } else {
        if (!in_array($st, array('P', 'A', 'H', 'L'), true)) fail('Invalid attendance.');
        q('INSERT INTO lk_attendance (staff_id, att_date, status) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE status = VALUES(status)', array($s['id'], $date, $st));
    }
    out(array());
}

function r_staff_pay_add($in) {
    $u = authed();
    $s = own_staff($u, field($in, 'staff_id'));
    $kind = field($in, 'kind');
    if (!in_array($kind, array('salary', 'advance', 'bonus'), true)) fail('Invalid payment type.');
    $amount = need_amount(field($in, 'amount'));
    $date = need_date(field($in, 'date'));
    $note = clean(field($in, 'note'), 255);
    db()->beginTransaction();
    // Money paid out also goes in the cash book, so cash in hand stays right.
    $cashId = null;
    if (field($in, 'to_cashbook', true)) {
        q("INSERT INTO lk_cash (user_id, business_id, kind, category, amount, note, mode, account, entry_date, created_at) VALUES (?, ?, 'out', 'Salary', ?, ?, 'cash', '', ?, NOW())",
            array($u['id'], $u['biz'], $amount, ucfirst($kind) . ' - ' . $s['name'], $date));
        $cashId = last_id();
    }
    q('INSERT INTO lk_staff_pay (staff_id, kind, amount, note, pay_date, cash_id, created_at) VALUES (?, ?, ?, ?, ?, ?, NOW())', array($s['id'], $kind, $amount, $note, $date, $cashId));
    $id = last_id();
    db()->commit();
    out(array('id' => $id));
}

function r_staff_pay_delete($in) {
    $u = authed();
    $p = q1('SELECT p.id, p.cash_id FROM lk_staff_pay p JOIN lk_staff s ON s.id = p.staff_id WHERE p.id = ? AND s.user_id = ? AND s.business_id = ?',
        array((int)field($in, 'id'), $u['id'], $u['biz']));
    if (!$p) fail('Payment not found.', 404);
    q('DELETE FROM lk_staff_pay WHERE id = ?', array($p['id']));
    if ($p['cash_id']) q('DELETE FROM lk_cash WHERE id = ? AND user_id = ?', array($p['cash_id'], $u['id']));
    out(array());
}
