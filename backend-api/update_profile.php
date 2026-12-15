<?php
ini_set('display_errors', 0);
ini_set('log_errors', 1);
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
require_once 'db_connect.php';

$response = array();

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    $response['status'] = 'error';
    $response['message'] = 'Mètode no permès.';
    echo json_encode($response, JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$contentType = isset($_SERVER['CONTENT_TYPE']) ? $_SERVER['CONTENT_TYPE'] : '';
$isJson = stripos($contentType, 'application/json') !== false;

if ($isJson) {
    $rawInput = file_get_contents('php://input');
    $data = json_decode($rawInput, true);

    if (!is_array($data)) {
        $response['status'] = 'error';
        $response['message'] = 'JSON no vàlid.';
        echo json_encode($response, JSON_UNESCAPED_UNICODE);
        $conn->close();
        exit;
    }

    $user_id = isset($data['user_id']) ? intval($data['user_id']) : (isset($data['userId']) ? intval($data['userId']) : 0);
    if ($user_id <= 0) {
        $response['status'] = 'error';
        $response['message'] = 'Falta user_id.';
        echo json_encode($response, JSON_UNESCAPED_UNICODE);
        $conn->close();
        exit;
    }

    $categoriesList = array();
    if (isset($data['categories']) && is_array($data['categories'])) {
        $categoriesList = $data['categories'];
    } elseif (isset($data['categoryIds']) && is_array($data['categoryIds'])) {
        $categoriesList = $data['categoryIds'];
    } elseif (isset($data['ids']) && is_array($data['ids'])) {
        $categoriesList = $data['ids'];
    }

    $conn->begin_transaction();
    try {
        $del = $conn->prepare("DELETE FROM reparador_categories WHERE usuari_id = ?");
        $del->bind_param("i", $user_id);
        $del->execute();
        $del->close();

        if (!empty($categoriesList)) {
            $ins = $conn->prepare("INSERT INTO reparador_categories (usuari_id, categoria_id) VALUES (?, ?)");
            foreach ($categoriesList as $catId) {
                $catInt = intval($catId);
                if ($catInt > 0) {
                    $ins->bind_param("ii", $user_id, $catInt);
                    $ins->execute();
                }
            }
            $ins->close();
        }

        $conn->commit();
        $response['status'] = 'success';
        $response['message'] = 'Habilitats actualitzades.';
    } catch (Exception $e) {
        $conn->rollback();
        $response['status'] = 'error';
        $response['message'] = 'Error actualitzant habilitats: ' . $e->getMessage();
    }

    echo json_encode($response, JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

// --- Flux Multipart / POST (EditProfileActivity) ---
if (!isset($_POST['user_id']) || !isset($_POST['nom_complet'])) {
    $response['status'] = 'error';
    $response['message'] = 'Falten dades obligatòries.';
    echo json_encode($response, JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$user_id = intval($_POST['user_id']);
$nom_complet = trim($_POST['nom_complet']);
$password = isset($_POST['password']) ? trim($_POST['password']) : '';
$descripcio = isset($_POST['descripcio']) ? trim($_POST['descripcio']) : '';
$categories_str = isset($_POST['categories']) ? trim($_POST['categories']) : '';

if ($user_id <= 0 || $nom_complet === '') {
    $response['status'] = 'error';
    $response['message'] = 'Dades no vàlides.';
    echo json_encode($response, JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

// Comprovem si es puja una nova foto amb clau "photo"
$nou_filename = null;
if (isset($_FILES['photo']) && $_FILES['photo']['error'] === UPLOAD_ERR_OK) {
    $tmp_name = $_FILES['photo']['tmp_name'];
    $name = basename($_FILES['photo']['name']);
    $ext = strtolower(pathinfo($name, PATHINFO_EXTENSION));
    $filename = "profile_" . time() . "_" . uniqid() . ($ext !== "" ? "." . $ext : "");

    $upload_dir = __DIR__ . "/uploads/";
    if (!is_dir($upload_dir)) {
        mkdir($upload_dir, 0755, true);
    }

    if (move_uploaded_file($tmp_name, $upload_dir . $filename)) {
        $nou_filename = $filename;
    }
}

// Construïm l'UPDATE dinàmicament segons si hi ha nova foto i/o nova contrasenya
$fields = ["nom_complet = ?", "descripcio = ?"];
$types = "ss";
$params = [&$nom_complet, &$descripcio];

if ($nou_filename !== null) {
    $fields[] = "foto_perfil = ?";
    $types .= "s";
    $params[] = &$nou_filename;
}

if ($password !== '') {
    $password_hash = password_hash($password, PASSWORD_DEFAULT);
    $fields[] = "password_hash = ?";
    $types .= "s";
    $params[] = &$password_hash;
}

$types .= "i";
$params[] = &$user_id;

$sql = "UPDATE usuaris SET " . implode(", ", $fields) . " WHERE id = ?";
$stmt = $conn->prepare($sql);

if (!$stmt) {
    $response['status'] = 'error';
    $response['message'] = 'Error preparant la consulta: ' . $conn->error;
    echo json_encode($response, JSON_UNESCAPED_UNICODE);
    $conn->close();
    exit;
}

$bindArgs = array_merge([$types], $params);
call_user_func_array([$stmt, 'bind_param'], $bindArgs);

if ($stmt->execute()) {
    // Si ens passen categories en text (p. ex. "1,2,5"), sincronitzem reparador_categories
    if ($categories_str !== '') {
        $del = $conn->prepare("DELETE FROM reparador_categories WHERE usuari_id = ?");
        $del->bind_param("i", $user_id);
        $del->execute();
        $del->close();

        $cat_ids = explode(",", $categories_str);
        $ins = $conn->prepare("INSERT INTO reparador_categories (usuari_id, categoria_id) VALUES (?, ?)");
        foreach ($cat_ids as $cat_id) {
            $cat_int = intval(trim($cat_id));
            if ($cat_int > 0) {
                $ins->bind_param("ii", $user_id, $cat_int);
                $ins->execute();
            }
        }
        $ins->close();
    }

    $response['status'] = 'success';
    $response['message'] = 'Perfil actualitzat correctament.';
} else {
    $response['status'] = 'error';
    $response['message'] = 'Error actualitzant el perfil: ' . $stmt->error;
}

$stmt->close();
echo json_encode($response, JSON_UNESCAPED_UNICODE);
$conn->close();
?>