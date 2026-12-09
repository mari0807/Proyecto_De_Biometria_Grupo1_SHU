<?php

declare(strict_types=1);

/**
 * Copia este fichero en el hosting como config.php (junto a src/)
 * y rellena password + secreto. NO lo subas a GitHub con la contraseña.
 */
return [
    'db' => [
        'host' => 'sql304.infinityfree.com',
        'puerto' => '3306',
        'nombre' => 'if0_43657821_QueAire_Biometria',
        'usuario' => 'if0_43657821',
        'password' => 'PON_AQUI_TU_PASSWORD_MYSQL',
    ],
    'auth_secreto' => 'cambia-este-secreto-largo-y-raro',
    'token_ttl' => 600,
];
