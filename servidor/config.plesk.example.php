<?php

declare(strict_types=1);

/**
 * Copia este fichero en el hosting como config.php (junto a src/ y api/)
 * dentro de httpdocs. Datos MySQL: Plesk → Databases → Connection Info.
 * NO subas a GitHub las contraseñas reales.
 *
 * correo_modo:
 *   - "php"   → mail() del servidor (buzón creado en Plesk → Mail)
 *   - "smtp"  → Gmail u otro SMTP externo
 *   - "archivo" → solo escribe en tmp/correos (pruebas)
 */
return [
    'db' => [
        'host' => 'localhost',
        'puerto' => '3306',
        'nombre' => 'PON_NOMBRE_BD_PLESK',
        'usuario' => 'PON_USUARIO_BD_PLESK',
        'password' => 'PON_PASSWORD_BD_PLESK',
    ],
    'auth_secreto' => 'cambia-este-secreto-largo-y-raro',
    'token_ttl' => 600,
    'confirmacion_ttl' => 86400,
    'url_base' => 'https://rsanrod1.upv.edu.es',
    'correo_modo' => 'php',
    'smtp' => [
        // Con correo_modo = php solo hace falta from (el buzón de Plesk):
        'host' => '',
        'puerto' => '587',
        'usuario' => '',
        'password' => '',
        'from' => 'soporte@rsanrod1.upv.edu.es',
        'from_nombre' => 'QuéAire',
    ],
];
