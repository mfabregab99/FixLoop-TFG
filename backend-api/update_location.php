<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

$inputJSON = file_get_contents('php://input');
$input = json_decode($inputJSON, true);

$user_id = isset($input['user_id']) ? intval($input['user_id']) : 0;
$latitud = (isset($input['latitud']) && is_numeric($input['latitud'])) ? floatval($input['latitud']) : null;
$longitud = (isset($input['longitud']) && is_numeric($input['longitud'])) ? floatval($input['longitud']) : null;

if ($user_id <= 0 || $latitud === null || $longitud === null) {
    echo json_encode(array(
        "status" => "error",
        "message" => "Dades d'ubicació o usuari no vàlides."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$sql = "UPDATE usuaris SET latitud = ?, longitud = ? WHERE id = ?";
$stmt = $conn->prepare($sql);
$stmt->bind_param("ddi", $latitud, $longitud, $user_id);

if ($stmt->execute()) {
    echo json_encode(array(
        "status" => "success",
        "message" => "Ubicació actualitzada."
    ), JSON_UNESCAPED_UNICODE);
} else {
    echo json_encode(array(
        "status" => "error",
        "message" => "Error en actualitzar la ubicació: " . $stmt->error
    ), JSON_UNESCAPED_UNICODE);
}

$stmt->close();
$conn->close();
?>