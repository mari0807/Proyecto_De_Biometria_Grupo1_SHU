<?php

declare(strict_types=1);

namespace QueAire\BusinessLogic;

interface CorreoEnviador
{
    public function enviar(string $para, string $asunto, string $cuerpoTexto): bool;
}
