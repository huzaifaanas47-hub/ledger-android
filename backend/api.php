<?php
// Ledger API v2. Call it as api.php?r=<route>.
// Token travels in X-Token, the chosen business in X-Biz (shared hosting often strips "Authorization").
define('LEDGER_API', 1);
require __DIR__ . '/config.php';
require __DIR__ . '/inc/core.php';

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');

set_exception_handler(function ($e) {
    error_log('Ledger API: ' . $e->getMessage());
    fail('Server error. Please try again.', 500);
});

// route => file in inc/ that holds function r_<route>()
$ROUTES = array(
    'ping' => 'auth', 'register' => 'auth', 'login' => 'auth', 'logout' => 'auth', 'me' => 'auth',
    'profile_update' => 'auth', 'password_change' => 'auth', 'logout_all' => 'auth',
    'biz_add' => 'auth', 'biz_update' => 'auth', 'biz_delete' => 'auth',

    'parties' => 'khata', 'party_add' => 'khata', 'party_update' => 'khata', 'party_delete' => 'khata',
    'entries' => 'khata', 'entry_add' => 'khata', 'entry_update' => 'khata', 'entry_delete' => 'khata',

    'cash_list' => 'cash', 'cash_add' => 'cash', 'cash_update' => 'cash', 'cash_delete' => 'cash',
    'cash_categories' => 'cash',

    'items' => 'stock', 'item_add' => 'stock', 'item_update' => 'stock', 'item_delete' => 'stock',
    'item_moves' => 'stock', 'stock_move' => 'stock', 'stock_move_delete' => 'stock',

    'bills' => 'bills', 'bill_get' => 'bills', 'bill_add' => 'bills', 'bill_delete' => 'bills',

    'staff' => 'staff', 'staff_add' => 'staff', 'staff_update' => 'staff', 'staff_delete' => 'staff',
    'staff_month' => 'staff', 'attendance_set' => 'staff', 'staff_pay_add' => 'staff', 'staff_pay_delete' => 'staff',

    'dashboard' => 'report', 'report' => 'report', 'export' => 'report',
);
$READ_ONLY = array('ping', 'me', 'parties', 'entries', 'cash_list', 'cash_categories', 'items', 'item_moves',
    'bills', 'bill_get', 'staff', 'staff_month', 'dashboard', 'report', 'export');

$r = isset($_GET['r']) ? (string)$_GET['r'] : '';
if (!isset($ROUTES[$r])) fail('Unknown request.', 404);
if (!in_array($r, $READ_ONLY, true) && $_SERVER['REQUEST_METHOD'] !== 'POST') fail('Use POST.', 405);

$in = json_decode(file_get_contents('php://input'), true);
if (!is_array($in)) $in = array();

ensure_schema();
require __DIR__ . '/inc/r_' . $ROUTES[$r] . '.php';
call_user_func('r_' . $r, $in);
fail('No reply.', 500);
