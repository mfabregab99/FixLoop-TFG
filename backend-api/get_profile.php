<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

$inputJSON = file_get_contents('php://input');
$input = json_decode($inputJSON, true);
$user_id = isset($input['user_id']) ? intval($input['user_id']) : 0;

if ($user_id <= 0) {
    echo json_encode(null, JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$sql = "SELECT
            u.id,
            u.nom_complet,
            u.email,
            u.tipus,
            u.es_pro,
            u.foto_perfil,
            u.descripcio,
            u.latitud,
            u.longitud,
            COALESCE(GROUP_CONCAT(c.nom ORDER BY c.nom SEPARATOR ', '), '') AS llista_categories,
            COALESCE(GROUP_CONCAT(c.id ORDER BY c.id SEPARATOR ','), '') AS categories_ids
        FROM usuaris u
        LEFT JOIN reparador_categories rc ON u.id = rc.usuari_id
        LEFT JOIN categories c ON rc.categoria_id = c.id
        WHERE u.id = ?
        GROUP BY u.id
        LIMIT 1";

$stmt = $conn->prepare($sql);
$stmt->bind_param("i", $user_id);
$stmt->execute();
$result = $stmt->get_result();

if ($result && $row = $result->fetch_assoc()) {
    $row['id'] = intval($row['id']);
    $row['es_pro'] = (bool)$row['es_pro'];
    $row['latitud'] = $row['latitud'] !== null ? floatval($row['latitud']) : 0.0;
    $row['longitud'] = $row['longitud'] !== null ? floatval($row['longitud']) : 0.0;
    echo json_encode($row, JSON_UNESCAPED_UNICODE);
} else {
    echo json_encode(null, JSON_UNESCAPED_UNICODE);
}

$stmt->close();
$conn->close();
?>