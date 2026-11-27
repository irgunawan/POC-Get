<?php
/**
 * POC-Get Server Directory Receiver (upload.php)
 * Pembuat: irgun.web.id
 *
 * Cara Pakai:
 * Letakkan file `upload.php` ini di direktori server Anda (misal: https://irgun.web.id/poc-logs/upload.php).
 * Aplikasi Android POC-Get akan mengirim file laporan hardware (.json dan .txt) ke direktori `reports/`
 * yang berada satu folder dengan skrip ini.
 */

header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: POST, GET, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, X-POC-Creator, X-POC-Device-ID, X-POC-Device-Model');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(200);
    exit;
}

$targetDir = __DIR__ . '/reports';
if (!is_dir($targetDir)) {
    mkdir($targetDir, 0755, true);
}

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    echo json_encode([
        'status' => 'ready',
        'app' => 'POC-Get Server Receiver',
        'creator' => 'irgun.web.id',
        'message' => 'Gunakan metode POST dari aplikasi Android POC-Get (tombol PUSH) untuk mengunggah laporan hardware.'
    ], JSON_PRETTY_PRINT);
    exit;
}

$savedFiles = [];
$deviceId = isset($_POST['device_id']) ? preg_replace('/[^a-zA-Z0-9_-]/', '', $_POST['device_id']) : 'unknown';
$deviceModel = isset($_POST['device_model']) ? preg_replace('/[^a-zA-Z0-9_-]/', '_', $_POST['device_model']) : 'PoC_Radio';
$timestamp = date('Ymd_His');

// 1. Terima file multipart/form-data ("file" untuk JSON dan "report_txt" untuk TXT)
foreach (['file', 'report_txt'] as $field) {
    if (isset($_FILES[$field]) && $_FILES[$field]['error'] === UPLOAD_ERR_OK) {
        $origName = basename($_FILES[$field]['name']);
        $safeName = preg_replace('/[^a-zA-Z0-9._-]/', '_', $origName);
        $destPath = $targetDir . '/' . $safeName;
        if (move_uploaded_file($_FILES[$field]['tmp_name'], $destPath)) {
            $savedFiles[] = 'reports/' . $safeName;
        }
    }
}

// 2. Fallback apabila dikirim sebagai raw JSON body atau field json_payload
if (empty($savedFiles)) {
    $rawPayload = isset($_POST['json_payload']) ? $_POST['json_payload'] : file_get_contents('php://input');
    if (!empty($rawPayload)) {
        $fallbackName = "POC-Get_{$deviceModel}_{$deviceId}_{$timestamp}.json";
        $destPath = $targetDir . '/' . $fallbackName;
        if (file_put_contents($destPath, $rawPayload) !== false) {
            $savedFiles[] = 'reports/' . $fallbackName;
        }
    }
}

if (!empty($savedFiles)) {
    http_response_code(200);
    echo json_encode([
        'status' => 'success',
        'creator' => 'irgun.web.id',
        'device_id' => $deviceId,
        'device_model' => $deviceModel,
        'saved_files' => $savedFiles,
        'received_at' => date('c')
    ], JSON_PRETTY_PRINT);
} else {
    http_response_code(400);
    echo json_encode([
        'status' => 'error',
        'message' => 'Tidak ada file laporan hardware yang diterima.'
    ], JSON_PRETTY_PRINT);
}
