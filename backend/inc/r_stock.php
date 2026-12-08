<?php
// Stock book: items, stock in and stock out.
if (!defined('LEDGER_API')) { http_response_code(403); exit; }

function item_row($r) {
    return array('id' => (int)$r['id'], 'name' => $r['name'], 'unit' => $r['unit'], 'sale_price' => money_r($r['sale_price']),
        'cost_price' => money_r($r['cost_price']), 'qty' => round((float)$r['qty'], 3), 'low_stock' => round((float)$r['low_stock'], 3),
        'is_low' => (float)$r['low_stock'] > 0 && (float)$r['qty'] <= (float)$r['low_stock']);
}

function item_input($in) {
    $name = clean(field($in, 'name'), 100);
    if ($name === '') fail('Please enter the item name.');
    $unit = clean(field($in, 'unit'), 20);
    return array($name, $unit === '' ? 'pcs' : $unit, need_amount(field($in, 'sale_price', 0), true),
        need_amount(field($in, 'cost_price', 0), true), need_amount(field($in, 'low_stock', 0), true));
}

function r_items($in) {
    $u = authed();
    $list = array(); $value = 0.0; $low = 0;
    foreach (qall('SELECT * FROM lk_items WHERE user_id = ? AND business_id = ? AND deleted = 0 ORDER BY name', array($u['id'], $u['biz'])) as $r) {
        $row = item_row($r);
        if ($row['qty'] > 0) $value += $row['qty'] * $row['cost_price'];
        if ($row['is_low']) $low++;
        $list[] = $row;
    }
    out(array('items' => $list, 'stock_value' => money_r($value), 'low_count' => $low));
}

function r_item_add($in) {
    $u = authed();
    list($name, $unit, $sale, $cost, $low) = item_input($in);
    q('INSERT INTO lk_items (user_id, business_id, name, unit, sale_price, cost_price, low_stock, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $u['biz'], $name, $unit, $sale, $cost, $low));
    $id = last_id();
    $open = field($in, 'opening_qty', '');
    if ($open !== '' && is_numeric($open) && (float)$open > 0) {
        add_move($u, $id, 'in', need_qty($open), $cost, 'Opening stock', date('Y-m-d'), null);
    }
    out(array('id' => $id));
}

function r_item_update($in) {
    $u = authed();
    $it = own_item($u, field($in, 'id'));
    list($name, $unit, $sale, $cost, $low) = item_input($in);
    q('UPDATE lk_items SET name = ?, unit = ?, sale_price = ?, cost_price = ?, low_stock = ? WHERE id = ?', array($name, $unit, $sale, $cost, $low, $it['id']));
    out(array());
}

function r_item_delete($in) {
    $u = authed();
    $it = own_item($u, field($in, 'id'));
    q('UPDATE lk_items SET deleted = 1 WHERE id = ?', array($it['id']));
    out(array());
}

/** Records a movement and keeps lk_items.qty in step. */
function add_move($u, $itemId, $kind, $qty, $price, $note, $date, $billId) {
    q('INSERT INTO lk_stock_moves (user_id, item_id, kind, qty, price, note, move_date, bill_id, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())',
        array($u['id'], $itemId, $kind, $qty, $price, $note, $date, $billId));
    q('UPDATE lk_items SET qty = qty ' . ($kind === 'in' ? '+' : '-') . ' ? WHERE id = ?', array($qty, $itemId));
    return last_id();
}

function r_item_moves($in) {
    $u = authed();
    $it = own_item($u, gparam('item_id', 0));
    $list = array();
    foreach (qall('SELECT id, kind, qty, price, note, move_date, bill_id FROM lk_stock_moves WHERE item_id = ? AND user_id = ? ORDER BY move_date DESC, id DESC LIMIT 500', array($it['id'], $u['id'])) as $r) {
        $list[] = array('id' => (int)$r['id'], 'kind' => $r['kind'], 'qty' => round((float)$r['qty'], 3), 'price' => money_r($r['price']),
            'note' => $r['note'], 'date' => $r['move_date'], 'bill_id' => $r['bill_id'] ? (int)$r['bill_id'] : 0);
    }
    out(array('item' => item_row($it), 'moves' => $list));
}

function r_stock_move($in) {
    $u = authed();
    $it = own_item($u, field($in, 'item_id'));
    $kind = field($in, 'kind') === 'out' ? 'out' : 'in';
    $qty = need_qty(field($in, 'qty'));
    $price = need_amount(field($in, 'price', 0), true);
    db()->beginTransaction();
    add_move($u, $it['id'], $kind, $qty, $price, clean(field($in, 'note'), 255), need_date(field($in, 'date')), null);
    db()->commit();
    $now = own_item($u, $it['id']);
    out(array('qty' => round((float)$now['qty'], 3)));
}

function r_stock_move_delete($in) {
    $u = authed();
    $m = q1('SELECT m.id, m.kind, m.qty, m.item_id, m.bill_id FROM lk_stock_moves m JOIN lk_items i ON i.id = m.item_id
        WHERE m.id = ? AND m.user_id = ? AND i.business_id = ?', array((int)field($in, 'id'), $u['id'], $u['biz']));
    if (!$m) fail('Entry not found.', 404);
    if ($m['bill_id']) fail('This came from a bill. Delete the bill instead.');
    db()->beginTransaction();
    q('DELETE FROM lk_stock_moves WHERE id = ?', array($m['id']));
    q('UPDATE lk_items SET qty = qty ' . ($m['kind'] === 'in' ? '-' : '+') . ' ? WHERE id = ?', array($m['qty'], $m['item_id']));
    db()->commit();
    out(array());
}
