<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

$inputJSON = file_get_contents('php://input');
$input = json_decode($inputJSON, true);

$xat_id = isset($input['xat_id']) ? intval($input['xat_id']) : 0;

if ($xat_id <= 0) {
    echo json_encode(array(
        "status" => "error",
        "message" => "xat_id no vàlid."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$sql = "SELECT
            x.id AS xat_id,
            x.sollicitud_id,
            x.client_id,
            x.reparador_id,
            s.titol AS titol_sollicitud,
            s.estat AS estat_sollicitud,
            EXISTS (
                SELECT 1
                FROM valoracions v
                WHERE v.sollicitud_id = x.sollicitud_id
                  AND v.autor_id = x.client_id
            ) AS ja_valorada
        FROM xats x
        LEFT JOIN sollicituds s ON x.sollicitud_id = s.id
        WHERE x.id = ?";

$stmt = $conn->prepare($sql);
$stmt->bind_param("i", $xat_id);
$stmt->execute();
$result = $stmt->get_result();

if ($result && $result->num_rows > 0) {
    $row = $result->fetch_assoc();
    echo json_encode(array(
        "status" => "success",
        "xat_id" => intval($row['xat_id']),
        "sollicitud_id" => $row['sollicitud_id'] !== null ? intval($row['sollicitud_id']) : 0,
        "client_id" => intval($row['client_id']),
        "reparador_id" => intval($row['reparador_id']),
        "titol_sollicitud" => $row['titol_sollicitud'],
        "estat" => $row['estat_sollicitud'],
        "ja_valorada" => (bool)$row['ja_valorada']
    ), JSON_UNESCAPED_UNICODE);
} else {
    echo json_encode(array(
        "status" => "error",
        "message" => "No s'ha trobat el xat."
    ), JSON_UNESCAPED_UNICODE);
}

$stmt->close();
$conn->close();
?>