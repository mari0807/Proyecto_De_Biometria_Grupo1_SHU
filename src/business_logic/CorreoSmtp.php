<?php

declare(strict_types=1);

namespace QueAire\BusinessLogic;

/**
 * SMTP básico (AUTH LOGIN + STARTTLS, puerto 587).
 * Pensado para Gmail / SMTP externo (Plesk UPV u otro hosting).
 */
final class CorreoSmtp implements CorreoEnviador
{
    public function __construct(
        private string $host,
        private int $puerto,
        private string $usuario,
        private string $password,
        private string $from,
        private string $fromNombre = 'QuéAire'
    ) {
    }

    public function enviar(string $para, string $asunto, string $cuerpoTexto): bool
    {
        $socket = @stream_socket_client(
            "tcp://{$this->host}:{$this->puerto}",
            $errno,
            $errstr,
            20,
            STREAM_CLIENT_CONNECT
        );
        if ($socket === false) {
            return false;
        }

        stream_set_timeout($socket, 20);

        try {
            $this->esperar($socket, 220);
            $this->enviarLinea($socket, 'EHLO queaire.local');
            $this->esperar($socket, 250);

            $this->enviarLinea($socket, 'STARTTLS');
            $this->esperar($socket, 220);
            if (!stream_socket_enable_crypto($socket, true, STREAM_CRYPTO_METHOD_TLS_CLIENT)) {
                return false;
            }

            $this->enviarLinea($socket, 'EHLO queaire.local');
            $this->esperar($socket, 250);

            $this->enviarLinea($socket, 'AUTH LOGIN');
            $this->esperar($socket, 334);
            $this->enviarLinea($socket, base64_encode($this->usuario));
            $this->esperar($socket, 334);
            $this->enviarLinea($socket, base64_encode($this->password));
            $this->esperar($socket, 235);

            $this->enviarLinea($socket, 'MAIL FROM:<' . $this->from . '>');
            $this->esperar($socket, 250);
            $this->enviarLinea($socket, 'RCPT TO:<' . $para . '>');
            $this->esperar($socket, 250);

            $this->enviarLinea($socket, 'DATA');
            $this->esperar($socket, 354);

            $fromNombre = $this->codificarCabecera($this->fromNombre);
            $asuntoCab = $this->codificarCabecera($asunto);
            $cuerpo = str_replace(["\r\n", "\r"], "\n", $cuerpoTexto);
            $cuerpo = str_replace("\n.", "\n..", $cuerpo);
            $cuerpo = str_replace("\n", "\r\n", $cuerpo);

            $mensaje = "From: {$fromNombre} <{$this->from}>\r\n"
                . "To: <{$para}>\r\n"
                . "Subject: {$asuntoCab}\r\n"
                . "MIME-Version: 1.0\r\n"
                . "Content-Type: text/plain; charset=UTF-8\r\n"
                . "Content-Transfer-Encoding: 8bit\r\n"
                . "\r\n"
                . $cuerpo
                . "\r\n.";
            $this->enviarLinea($socket, $mensaje);
            $this->esperar($socket, 250);
            $this->enviarLinea($socket, 'QUIT');

            return true;
        } catch (\RuntimeException) {
            return false;
        } finally {
            fclose($socket);
        }
    }

    /** @param resource $socket */
    private function enviarLinea($socket, string $linea): void
    {
        fwrite($socket, $linea . "\r\n");
    }

    /** @param resource $socket */
    private function esperar($socket, int $codigo): void
    {
        $respuesta = '';
        while (($linea = fgets($socket, 515)) !== false) {
            $respuesta .= $linea;
            if (isset($linea[3]) && $linea[3] === ' ') {
                break;
            }
        }
        if ($respuesta === '' || (int) substr($respuesta, 0, 3) !== $codigo) {
            throw new \RuntimeException('SMTP inesperado: ' . trim($respuesta));
        }
    }

    private function codificarCabecera(string $texto): string
    {
        if (preg_match('/^[\x20-\x7E]*$/', $texto) === 1) {
            return $texto;
        }

        return '=?UTF-8?B?' . base64_encode($texto) . '?=';
    }
}
