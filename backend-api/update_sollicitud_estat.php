<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

$inputJSON = file_get_contents('php://input');
$input = json_decode($inputJSON, true);

$xat_id = isset($input['xat_id']) ? intval($input['xat_id']) : 0;
$usuari_id = isset($input['usuari_id']) ? intval($input['usuari_id']) : 0;
$accio = isset($input['accio']) ? trim($input['accio']) : '';

if ($xat_id <= 0 || $usuari_id <= 0 || empty($accio)) {
    echo json_encode(array(
        "status" => "error",
        "message" => "Falten dades obligatòries (xat_id, usuari_id o accio)."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

// Consultem el xat i l'estat actual de la sol·licitud associada
$sql = "SELECT
            x.id AS xat_id,
            x.sollicitud_id,
            x.client_id,
            x.reparador_id,
            s.estat AS estat_actual
        FROM xats x
        JOIN sollicituds s ON x.sollicitud_id = s.id
        WHERE x.id = ? AND x.sollicitud_id IS NOT NULL";

$stmt = $conn->prepare($sql);
$stmt->bind_param("i", $xat_id);
$stmt->execute();
$result = $stmt->get_result();

if (!$result || $result->num_rows === 0) {
    echo json_encode(array(
        "status" => "error",
        "message" => "No s'ha trobat el xat o no té cap sol·licitud associada."
    ), JSON_UNESCAPED_UNICODE);
    $stmt->close();
    $conn->close();
    exit;
}

$dades = $result->fetch_assoc();
$stmt->close();

$sollicitud_id = intval($dades['sollicitud_id']);
$client_id = intval($dades['client_id']);
$reparador_id = intval($dades['reparador_id']);
$estat_actual = $dades['estat_actual'];

$es_client = ($usuari_id === $client_id);
$es_reparador = ($usuari_id === $reparador_id);

if (!$es_client && !$es_reparador) {
    echo json_encode(array(
        "status" => "error",
        "message" => "No tens permís per modificar aquesta sol·licitud."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

// Definim les transicions permeses segons el rol i l'estat actual
$nou_estat = null;

switch ($accio) {
    case 'acceptar_reparador':
        // El reparador proposa/accepta fer la reparació quan està oberta
        if ($es_reparador && $estat_actual === 'oberta') {
            $nou_estat = 'pendent_confirmacio';
        }
        break;

    case 'confirmar_client':
        // El client confirma el reparador i comença la reparació
        if ($es_client && $estat_actual === 'pendent_confirmacio') {
            $nou_estat = 'en_proces';
        }
        break;

    case 'rebutjar_client':
        // Si el client no confirma la proposta, la sol·licitud torna a quedar oberta
        if ($es_client && $estat_actual === 'pendent_confirmacio') {
            $nou_estat = 'oberta';
        }
        break;

    case 'tancar_reparador':
        // El reparador marca la feina com a finalitzada per la seva banda
        if ($es_reparador && $estat_actual === 'en_proces') {
            $nou_estat = 'pendent_tancament';
        }
        break;

    case 'completar_client':
        // El client accepta el tancament i la sol·licitud queda completada
        if ($es_client && $estat_actual === 'pendent_tancament') {
            $nou_estat = 'completada';
        }
        break;

    default:
        $nou_estat = null;
        break;
}

if ($nou_estat === null) {
    echo json_encode(array(
        "status" => "error",
        "message" => "Acció no permesa per al teu rol o per a l'estat actual (" . $estat_actual . ")."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$updateSql = "UPDATE sollicituds SET estat = ? WHERE id = ?";
$updateStmt = $conn->prepare($updateSql);
$updateStmt->bind_param("si", $nou_estat, $sollicitud_id);

if ($updateStmt->execute()) {
    echo json_encode(array(
        "status" => "success",
        "message" => "Estat actualitzat correctament.",
        "estat" => $nou_estat
    ), JSON_UNESCAPED_UNICODE);
} else {
    echo json_encode(array(
        "status" => "error",
        "message" => "Error en actualitzar l'estat: " . $updateStmt->error
    ), JSON_UNESCAPED_UNICODE);
}

$updateStmt->close();
$conn->close();
?>