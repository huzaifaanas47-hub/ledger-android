<?php
// Home dashboard, reports and full backup export.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }
require_once __DIR__ . '/r_khata.php';
require_once __DIR__ . '/r_cash.php';
require_once __DIR__ . '/r_staff.php';

function r_dashboard($in) {
    $u = authed();
    $parties = party_rows($u);
    $get = 0.0; $give = 0.0; $due = array();
    $soon = date('Y-m-d', strtotime('+7 days'));
    foreach ($parties as $p) {
        if ($p['balance'] > 0) $get += $p['balance']; else $give -= $p['balance'];
        if ($p['balance'] > 0.005 && $p['due_date'] !== '' && $p['due_date'] <= $soon) $due[] = $p;
    }
    usort($due, function ($a, $b) { return strcmp($a['due_date'], $b['due_date']); });

    $today = date('Y-m-d'); $m1 = date('Y-m-01'); $m2 = date('Y-m-t');
    $t = q1("SELECT COALESCE(SUM(CASE WHEN kind='in' THEN amount END),0) AS i, COALESCE(SUM(CASE WHEN kind='out' THEN amount END),0) AS o
        FROM lk_cash WHERE user_id = ? AND business_id = ? AND entry_date = ?", array($u['id'], $u['biz'], $today));
    $m = q1("SELECT COALESCE(SUM(CASE WHEN kind='in' THEN amount END),0) AS i, COALESCE(SUM(CASE WHEN kind='out' THEN amount END),0) AS o
        FROM lk_cash WHERE user_id = ? AND business_id = ? AND entry_date BETWEEN ? AND ?", array($u['id'], $u['biz'], $m1, $m2));
    $s = q1('SELECT COALESCE(SUM(total),0) AS t, COUNT(*) AS n FROM lk_bills WHERE user_id = ? AND business_id = ? AND bill_date BETWEEN ? AND ?',
        array($u['id'], $u['biz'], $m1, $m2));
    $st = q1('SELECT COALESCE(SUM(CASE WHEN qty > 0 THEN qty * cost_price END),0) AS v, COALESCE(SUM(low_stock > 0 AND qty <= low_stock),0) AS low
        FROM lk_items WHERE user_id = ? AND business_id = ? AND deleted = 0', array($u['id'], $u['biz']));
    $payable = 0.0;
    foreach (qall('SELECT * FROM lk_staff WHERE user_id = ? AND business_id = ? AND deleted = 0', array($u['id'], $u['biz'])) as $row) {
        $sum = staff_summary($row, date('Y-m'));
        $payable += $sum['payable'];
    }

    out(array_merge(array(
        'to_get' => money_r($get), 'to_give' => money_r($give), 'party_count' => count($parties),
        'due_soon' => array_slice($due, 0, 20),
        'today_in' => money_r($t['i']), 'today_out' => money_r($t['o']),
        'month_in' => money_r($m['i']), 'month_out' => money_r($m['o']),
        'month_sales' => money_r($s['t']), 'month_bills' => (int)$s['n'],
        'stock_value' => money_r($st['v']), 'low_stock' => (int)$st['low'],
        'staff_payable' => money_r($payable),
    ), cash_balances($u)));
}

function r_report($in) {
    $u = authed();
    list($from, $to) = date_range();
    $cats = array('in' => array(), 'out' => array()); $tin = 0.0; $tout = 0.0;
    foreach (qall('SELECT kind, category, SUM(amount) AS total FROM lk_cash WHERE user_id = ? AND business_id = ? AND entry_date BETWEEN ? AND ? GROUP BY kind, category ORDER BY total DESC',
        array($u['id'], $u['biz'], $from, $to)) as $row) {
        $t = (float)$row['total'];
        $cats[$row['kind']][] = array('category' => $row['category'], 'total' => money_r($t));
        if ($row['kind'] === 'in') $tin += $t; else $tout += $t;
    }
    $days = array();
    foreach (qall("SELECT entry_date AS d, SUM(CASE WHEN kind='in' THEN amount ELSE 0 END) AS i, SUM(CASE WHEN kind='out' THEN amount ELSE 0 END) AS o
        FROM lk_cash WHERE user_id = ? AND business_id = ? AND entry_date BETWEEN ? AND ? GROUP BY entry_date ORDER BY entry_date", array($u['id'], $u['biz'], $from, $to)) as $row) {
        $days[] = array('date' => $row['d'], 'in' => money_r($row['i']), 'out' => money_r($row['o']));
    }
    $sales = q1('SELECT COALESCE(SUM(total),0) AS t, COALESCE(SUM(discount),0) AS d, COUNT(*) AS n FROM lk_bills WHERE user_id = ? AND business_id = ? AND bill_date BETWEEN ? AND ?',
        array($u['id'], $u['biz'], $from, $to));
    // Gross profit on billed stock items: (sale price - item cost) * qty.
    $gp = q1('SELECT COALESCE(SUM(l.amount - l.qty * i.cost_price),0) AS g FROM lk_bill_lines l JOIN lk_bills b ON b.id = l.bill_id JOIN lk_items i ON i.id = l.item_id
        WHERE b.user_id = ? AND b.business_id = ? AND b.bill_date BETWEEN ? AND ?', array($u['id'], $u['biz'], $from, $to));
    $kh = q1("SELECT COALESCE(SUM(CASE WHEN e.kind='gave' THEN e.amount END),0) AS gave, COALESCE(SUM(CASE WHEN e.kind='got' THEN e.amount END),0) AS got
        FROM lk_entries e JOIN lk_parties p ON p.id = e.party_id WHERE e.user_id = ? AND p.business_id = ? AND e.entry_date BETWEEN ? AND ?",
        array($u['id'], $u['biz'], $from, $to));
    $toGet = 0.0; $toGive = 0.0;
    foreach (party_rows($u) as $p) { if ($p['balance'] > 0) $toGet += $p['balance']; else $toGive -= $p['balance']; }
    out(array('from' => $from, 'to' => $to, 'total_in' => money_r($tin), 'total_out' => money_r($tout), 'net' => money_r($tin - $tout),
        'income_by_category' => $cats['in'], 'expense_by_category' => $cats['out'], 'days' => $days,
        'sales' => money_r($sales['t']), 'sales_discount' => money_r($sales['d']), 'bill_count' => (int)$sales['n'], 'gross_profit' => money_r($gp['g']),
        'khata_gave' => money_r($kh['gave']), 'khata_got' => money_r($kh['got']),
        'khata_to_get' => money_r($toGet), 'khata_to_give' => money_r($toGive)));
}

/** Everything in the current business as one JSON file (for backup). */
function r_export($in) {
    $u = authed();
    $a = array($u['id'], $u['biz']);
    $biz = q1('SELECT id, name, phone, address FROM lk_businesses WHERE id = ?', array($u['biz']));
    $data = array(
        'exported_at' => date('c'), 'schema' => SCHEMA_VERSION, 'business' => $biz,
        'parties' => qall('SELECT id, name, phone, type, address, due_date, deleted FROM lk_parties WHERE user_id = ? AND business_id = ?', $a),
        'entries' => qall('SELECT e.id, e.party_id, e.kind, e.amount, e.note, e.entry_date, e.bill_id FROM lk_entries e JOIN lk_parties p ON p.id = e.party_id WHERE e.user_id = ? AND p.business_id = ?', $a),
        'cash' => qall('SELECT id, kind, category, amount, note, mode, account, entry_date, bill_id FROM lk_cash WHERE user_id = ? AND business_id = ?', $a),
        'items' => qall('SELECT id, name, unit, sale_price, cost_price, qty, low_stock, deleted FROM lk_items WHERE user_id = ? AND business_id = ?', $a),
        'stock_moves' => qall('SELECT m.id, m.item_id, m.kind, m.qty, m.price, m.note, m.move_date, m.bill_id FROM lk_stock_moves m JOIN lk_items i ON i.id = m.item_id WHERE m.user_id = ? AND i.business_id = ?', $a),
        'bills' => qall('SELECT id, bill_no, party_id, customer_name, customer_phone, bill_date, subtotal, discount, total, paid, note FROM lk_bills WHERE user_id = ? AND business_id = ?', $a),
        'bill_lines' => qall('SELECT l.bill_id, l.item_id, l.name, l.qty, l.price, l.amount FROM lk_bill_lines l JOIN lk_bills b ON b.id = l.bill_id WHERE b.user_id = ? AND b.business_id = ?', $a),
        'staff' => qall('SELECT id, name, phone, salary, salary_type, joined, deleted FROM lk_staff WHERE user_id = ? AND business_id = ?', $a),
        'attendance' => qall('SELECT t.staff_id, t.att_date, t.status FROM lk_attendance t JOIN lk_staff s ON s.id = t.staff_id WHERE s.user_id = ? AND s.business_id = ?', $a),
        'staff_pay' => qall('SELECT p.id, p.staff_id, p.kind, p.amount, p.note, p.pay_date FROM lk_staff_pay p JOIN lk_staff s ON s.id = p.staff_id WHERE s.user_id = ? AND s.business_id = ?', $a),
    );
    out(array('backup' => $data));
}
