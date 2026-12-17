<?php

declare(strict_types=1);

namespace QueAire\BusinessLogic;

/** Envío con mail() del servidor (Plesk / hosting con correo local). */
final class CorreoPhpMail implements CorreoEnviador
{
    public function __construct(
        private string $from,
        private string $fromNombre = 'QuéAire'
    ) {
    }

    public function enviar(string $para, string $asunto, string $cuerpoTexto): bool
    {
        if ($this->from === '' || $para === '') {
            return false;
        }

        $fromNombre = $this->codificarCabecera($this->fromNombre);
        $asuntoCab = $this->codificarCabecera($asunto);
        $cabeceras = [
            'MIME-Version: 1.0',
            'Content-Type: text/plain; charset=UTF-8',
            'Content-Transfer-Encoding: 8bit',
            "From: {$fromNombre} <{$this->from}>",
            "Reply-To: {$this->from}",
        ];

        return @mail($para, $asuntoCab, $cuerpoTexto, implode("\r\n", $cabeceras));
    }

    private function codificarCabecera(string $texto): string
    {
        if (preg_match('/^[\x20-\x7E]*$/', $texto) === 1) {
            return $texto;
        }

        return '=?UTF-8?B?' . base64_encode($texto) . '?=';
    }
}
