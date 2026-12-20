<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

$inputJSON = file_get_contents('php://input');
$input = json_decode($inputJSON, true);

$usuari_id = 0;
if (is_array($input)) {
    if (isset($input['user_id'])) {
        $usuari_id = intval($input['user_id']);
    } elseif (isset($input['usuari_id'])) {
        $usuari_id = intval($input['usuari_id']);
    } elseif (isset($input['id'])) {
        $usuari_id = intval($input['id']);
    }
}

if ($usuari_id <= 0) {
    echo json_encode(array(), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$sql = "SELECT
            s.id, s.usuari_id, s.categoria_id, s.titol, s.descripcio, s.foto_url, s.data_creacio, s.estat,
            c.nom AS categoria_nom,
            u.nom_complet AS usuari_nom,
            u.foto_perfil AS usuari_foto,
            u.latitud AS latitud,
            u.longitud AS longitud
        FROM sollicituds s
        JOIN categories c ON s.categoria_id = c.id
        JOIN usuaris u ON s.usuari_id = u.id
        WHERE s.usuari_id = ?
        ORDER BY s.data_creacio DESC";

$stmt = $conn->prepare($sql);
$stmt->bind_param("i", $usuari_id);
$stmt->execute();
$result = $stmt->get_result();

$sollicituds = array();
while ($row = $result->fetch_assoc()) {
    $sollicituds[] = $row;
}

echo json_encode($sollicituds, JSON_UNESCAPED_UNICODE);
$stmt->close();
$conn->close();
?>