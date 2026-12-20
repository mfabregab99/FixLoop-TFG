<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

// Llegeix i descodifica el cos JSON de la petició
$inputJSON = file_get_contents('php://input');
$input = json_decode($inputJSON, true);

$sollicitud_id = isset($input['sollicitud_id']) ? intval($input['sollicitud_id']) : 0;
$autor_id = isset($input['autor_id']) ? intval($input['autor_id']) : 0;
$reparador_id = isset($input['reparador_id']) ? intval($input['reparador_id']) : 0;
$puntuacio = isset($input['puntuacio']) ? intval($input['puntuacio']) : 0;
$comentari = isset($input['comentari']) ? trim($input['comentari']) : '';

// Validació bàsica d'identificadors i rang d'estrelles (1-5)
if ($sollicitud_id <= 0 || $autor_id <= 0 || $reparador_id <= 0 || $puntuacio < 1 || $puntuacio > 5) {
    echo json_encode(array(
        "status" => "error",
        "message" => "Dades no vàlides per crear la valoració."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

// Verifiquem que la sol·licitud estigui completada i correspongui al client i reparador
$sqlCheck = "SELECT s.estat, x.client_id, x.reparador_id
             FROM sollicituds s
             JOIN xats x ON x.sollicitud_id = s.id
             WHERE s.id = ?
             LIMIT 1";
$stmtCheck = $conn->prepare($sqlCheck);
$stmtCheck->bind_param("i", $sollicitud_id);
$stmtCheck->execute();
$resCheck = $stmtCheck->get_result();

if (!$resCheck || $resCheck->num_rows === 0) {
    echo json_encode(array(
        "status" => "error",
        "message" => "No s'ha trobat la sol·licitud associada."
    ), JSON_UNESCAPED_UNICODE);
    $stmtCheck->close();
    $conn->close();
    exit;
}

$rowCheck = $resCheck->fetch_assoc();
$stmtCheck->close();

// Només es permet valorar feines ja completades
if ($rowCheck['estat'] !== 'completada') {
    echo json_encode(array(
        "status" => "error",
        "message" => "Només es pot valorar una feina completada."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

// Comprova que l'autor sigui el client i el reparador coincideixi amb el xat
if (intval($rowCheck['client_id']) !== $autor_id || intval($rowCheck['reparador_id']) !== $reparador_id) {
    echo json_encode(array(
        "status" => "error",
        "message" => "No tens permís per valorar aquesta reparació."
    ), JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$comentariParam = ($comentari === '') ? null : $comentari;

// Insereix la valoració; l'índex únic (sollicitud_id, autor_id) bloqueja duplicats
$sqlInsert = "INSERT INTO valoracions (sollicitud_id, autor_id, reparador_id, puntuacio, comentari)
              VALUES (?, ?, ?, ?, ?)";
$stmtInsert = $conn->prepare($sqlInsert);
$stmtInsert->bind_param("iiiis", $sollicitud_id, $autor_id, $reparador_id, $puntuacio, $comentariParam);

if (!$stmtInsert->execute()) {
    if ($conn->errno === 1062) {
        echo json_encode(array(
            "status" => "error",
            "message" => "Aquesta sol·licitud ja ha estat valorada."
        ), JSON_UNESCAPED_UNICODE);
    } else {
        echo json_encode(array(
            "status" => "error",
            "message" => "Error en guardar la valoració: " . $stmtInsert->error
        ), JSON_UNESCAPED_UNICODE);
    }
    $stmtInsert->close();
    $conn->close();
    exit;
}
$stmtInsert->close();

// Calculem mitjana i recompte actualitzats del reparador
$sqlStats = "SELECT ROUND(AVG(puntuacio), 1) AS valoracio_mitjana, COUNT(*) AS total_valoracions
             FROM valoracions
             WHERE reparador_id = ?";
$stmtStats = $conn->prepare($sqlStats);
$stmtStats->bind_param("i", $reparador_id);
$stmtStats->execute();
$stats = $stmtStats->get_result()->fetch_assoc();
$stmtStats->close();

echo json_encode(array(
    "status" => "success",
    "message" => "Valoració guardada correctament.",
    "valoracio_mitjana" => $stats['valoracio_mitjana'] !== null ? floatval($stats['valoracio_mitjana']) : 0.0,
    "total_valoracions" => intval($stats['total_valoracions'])
), JSON_UNESCAPED_UNICODE);

$conn->close();
?>