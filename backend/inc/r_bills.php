<?php
// Bill book: invoices. A bill reduces stock, puts any unpaid amount on the customer's khata,
// and puts the paid amount in the cash/bank book. Deleting a bill undoes all three.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }
require_once __DIR__ . '/r_stock.php';

function bill_head($r) {
    return array('id' => (int)$r['id'], 'bill_no' => (int)$r['bill_no'], 'party_id' => $r['party_id'] ? (int)$r['party_id'] : 0,
        'customer_name' => $r['customer_name'], 'customer_phone' => $r['customer_phone'], 'date' => $r['bill_date'],
        'subtotal' => money_r($r['subtotal']), 'discount' => money_r($r['discount']), 'total' => money_r($r['total']),
        'paid' => money_r($r['paid']), 'due' => money_r((float)$r['total'] - (float)$r['paid']), 'note' => $r['note']);
}

function r_bills($in) {
    $u = authed();
    list($from, $to) = date_range();
    $list = array(); $sum = 0.0; $due = 0.0;
    foreach (qall('SELECT * FROM lk_bills WHERE user_id = ? AND business_id = ? AND bill_date BETWEEN ? AND ? ORDER BY bill_date DESC, id DESC LIMIT 2000',
        array($u['id'], $u['biz'], $from, $to)) as $r) {
        $b = bill_head($r);
        $sum += $b['total']; $due += $b['due'];
        $list[] = $b;
    }
    out(array('from' => $from, 'to' => $to, 'bills' => $list, 'total_sales' => money_r($sum), 'total_due' => money_r($due)));
}

function own_bill($u, $id) {
    $b = q1('SELECT * FROM lk_bills WHERE id = ? AND user_id = ? AND business_id = ?', array((int)$id, $u['id'], $u['biz']));
    if (!$b) fail('Bill not found.', 404);
    return $b;
}

function r_bill_get($in) {
    $u = authed();
    $b = own_bill($u, gparam('id', 0));
    $lines = array();
    foreach (qall('SELECT item_id, name, qty, price, amount FROM lk_bill_lines WHERE bill_id = ? ORDER BY id', array($b['id'])) as $l) {
        $lines[] = array('item_id' => $l['item_id'] ? (int)$l['item_id'] : 0, 'name' => $l['name'], 'qty' => round((float)$l['qty'], 3),
            'price' => money_r($l['price']), 'amount' => money_r($l['amount']));
    }
    $biz = q1('SELECT name, phone, address FROM lk_businesses WHERE id = ?', array($u['biz']));
    out(array('bill' => bill_head($b), 'lines' => $lines, 'business' => $biz));
}

function r_bill_add($in) {
    $u = authed();
    $lines = field($in, 'lines', array());
    if (!is_array($lines) || count($lines) === 0) fail('Add at least one item to the bill.');
    if (count($lines) > 200) fail('A bill can have up to 200 lines.');

    $party = null;
    $pid = (int)field($in, 'party_id', 0);
    if ($pid > 0) $party = own_party($u, $pid);
    $cname = $party ? $party['name'] : clean(field($in, 'customer_name'), 100);
    $cphone = $party ? $party['phone'] : opt_phone(field($in, 'customer_phone'));
    $date = need_date(field($in, 'date'));
    $note = clean(field($in, 'note'), 255);
    $mode = field($in, 'paid_mode') === 'bank' ? 'online' : 'cash';

    $clean = array(); $subtotal = 0.0;
    foreach ($lines as $l) {
        if (!is_array($l)) fail('Bad bill line.');
        $itemId = (int)field($l, 'item_id', 0);
        $name = clean(field($l, 'name'), 100);
        if ($itemId > 0) { $it = own_item($u, $itemId); if ($name === '') $name = $it['name']; }
        if ($name === '') fail('Every line needs an item name.');
        $qty = need_qty(field($l, 'qty'));
        $price = need_amount(field($l, 'price'), true);
        $amt = round($qty * $price, 2);
        $subtotal += $amt;
        $clean[] = array($itemId > 0 ? $itemId : null, $name, $qty, $price, $amt);
    }
    $subtotal = round($subtotal, 2);
    $discount = need_amount(field($in, 'discount', 0), true);
    if ($discount > $subtotal) fail('Discount is more than the bill.');
    $total = round($subtotal - $discount, 2);
    $paid = $party ? need_amount(field($in, 'paid', 0), true) : $total; // walk-in customers pay in full
    if ($paid > $total) fail('Paid amount is more than the bill total.');

    db()->beginTransaction();
    $n = q1('SELECT COALESCE(MAX(bill_no), 0) + 1 AS n FROM lk_bills WHERE business_id = ? FOR UPDATE', array($u['biz']));
    $no = (int)$n['n'];
    q('INSERT INTO lk_bills (user_id, business_id, bill_no, party_id, customer_name, customer_phone, bill_date, subtotal, discount, total, paid, note, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $u['biz'], $no, $party ? $party['id'] : null, $cname, $cphone, $date, $subtotal, $discount, $total, $paid, $note));
    $bid = last_id();
    foreach ($clean as $c) {
        q('INSERT INTO lk_bill_lines (bill_id, item_id, name, qty, price, amount) VALUES (?, ?, ?, ?, ?, ?)', array($bid, $c[0], $c[1], $c[2], $c[3], $c[4]));
        if ($c[0]) add_move($u, $c[0], 'out', $c[2], $c[3], 'Bill #' . $no, $date, $bid);
    }
    if ($party) {
        q("INSERT INTO lk_entries (user_id, party_id, kind, amount, note, entry_date, bill_id, created_at) VALUES (?, ?, 'gave', ?, ?, ?, ?, NOW())",
            array($u['id'], $party['id'], $total, 'Bill #' . $no, $date, $bid));
        if ($paid > 0) {
            q("INSERT INTO lk_entries (user_id, party_id, kind, amount, note, entry_date, bill_id, created_at) VALUES (?, ?, 'got', ?, ?, ?, ?, NOW())",
                array($u['id'], $party['id'], $paid, 'Paid on bill #' . $no, $date, $bid));
        }
    }
    if ($paid > 0) {
        q("INSERT INTO lk_cash (user_id, business_id, kind, category, amount, note, mode, account, entry_date, bill_id, created_at)
            VALUES (?, ?, 'in', 'Sales', ?, ?, ?, '', ?, ?, NOW())",
            array($u['id'], $u['biz'], $paid, 'Bill #' . $no . ($cname !== '' ? ' - ' . $cname : ''), $mode, $date, $bid));
    }
    db()->commit();
    out(array('id' => $bid, 'bill_no' => $no));
}

function r_bill_delete($in) {
    $u = authed();
    $b = own_bill($u, field($in, 'id'));
    $bid = (int)$b['id'];
    db()->beginTransaction();
    foreach (qall('SELECT id, kind, qty, item_id FROM lk_stock_moves WHERE bill_id = ?', array($bid)) as $m) {
        q('UPDATE lk_items SET qty = qty ' . ($m['kind'] === 'in' ? '-' : '+') . ' ? WHERE id = ?', array($m['qty'], $m['item_id']));
    }
    q('DELETE FROM lk_stock_moves WHERE bill_id = ?', array($bid));
    q('DELETE FROM lk_entries WHERE bill_id = ? AND user_id = ?', array($bid, $u['id']));
    q('DELETE FROM lk_cash WHERE bill_id = ? AND user_id = ?', array($bid, $u['id']));
    q('DELETE FROM lk_bill_lines WHERE bill_id = ?', array($bid));
    q('DELETE FROM lk_bills WHERE id = ?', array($bid));
    db()->commit();
    out(array());
}
