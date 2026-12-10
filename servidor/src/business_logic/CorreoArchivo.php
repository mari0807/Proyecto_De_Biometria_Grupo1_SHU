<?php

declare(strict_types=1);

namespace QueAire\BusinessLogic;

/** Fallback local/tests: escribe el correo en servidor/tmp/correos/. */
final class CorreoArchivo implements CorreoEnviador
{
    public function __construct(private string $carpeta)
    {
    }

    public function enviar(string $para, string $asunto, string $cuerpoTexto): bool
    {
        if (!is_dir($this->carpeta) && !mkdir($this->carpeta, 0775, true) && !is_dir($this->carpeta)) {
            return false;
        }

        $seguro = preg_replace('/[^a-zA-Z0-9._-]+/', '_', $para) ?: 'correo';
        $nombre = gmdate('Ymd_His') . '_' . $seguro . '.txt';
        $contenido = "Para: {$para}\nAsunto: {$asunto}\n\n{$cuerpoTexto}\n";

        return file_put_contents($this->carpeta . DIRECTORY_SEPARATOR . $nombre, $contenido) !== false;
    }
}
