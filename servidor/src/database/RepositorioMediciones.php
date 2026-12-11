<?php

declare(strict_types=1);

namespace QueAire\Database;

interface RepositorioMediciones
{
    /**
     * Ultima medicion de cada nodo activo, con su contaminante, unidad y
     * categoria de calidad. Solo se incluyen nodos con al menos una medicion
     * (sin coordenadas no hay punto que pintar en el mapa).
     *
     * @return list<array{
     *   id_nodo: int,
     *   nombre: string,
     *   latitud: float,
     *   longitud: float,
     *   contaminante: string,
     *   unidad: string,
     *   valor: float,
     *   categoria: string,
     *   color: string,
     *   fecha_hora: string
     * }>
     */
    public function puntosMapa(): array;

    /**
     * Datos base de un nodo activo (la ubicacion sale de su ultima medicion).
     *
     * @return array{
     *   id_nodo: int,
     *   nombre: string,
     *   estado: string,
     *   contaminante: string,
     *   unidad: string,
     *   latitud: ?float,
     *   longitud: ?float
     * }|null
     */
    public function buscarNodo(int $idNodo): ?array;

    /**
     * Medicion mas reciente de un nodo.
     *
     * @return array{valor: float, categoria: string, color: string, fecha_hora: string}|null
     */
    public function ultimaMedicion(int $idNodo): ?array;

    /**
     * Serie historica de un nodo, en orden cronologico ascendente.
     *
     * @return list<array{fecha_hora: string, valor: float, categoria: string, color: string}>
     */
    public function historial(int $idNodo, int $limite): array;

    /**
     * Dias (UTC) con mediciones de los nodos del usuario.
     *
     * @return list<string>
     */
    public function diasRecorridos(int $idUsuario): array;

    /**
     * Mediciones geolocalizadas del usuario en un rango de fechas.
     *
     * @return list<array{
     *   id_medicion: int,
     *   id_nodo: int,
     *   nombre_nodo: string,
     *   valor: float,
     *   fecha_hora: string,
     *   latitud: float,
     *   longitud: float,
     *   contaminante: string,
     *   unidad: string,
     *   categoria: string,
     *   color: string
     * }>
     */
    public function medicionesRecorridos(int $idUsuario, ?string $desde, ?string $hasta): array;

    /**
     * Sensor vinculado al usuario (el de ultima_comunicacion mas reciente).
     *
     * @return array{
     *   id_nodo: int,
     *   nombre: string,
     *   estado: string,
     *   ultima_comunicacion: ?string,
     *   contaminante: string,
     *   unidad: string
     * }|null
     */
    public function sensorDelUsuario(int $idUsuario): ?array;

    /**
     * Sensor libre (activo y sin portador) para vincular en el registro.
     *
     * @return array{id_nodo: int, nombre: string, estado: string}|null
     */
    public function sensorLibre(int $idNodo): ?array;

    /** Asigna un sensor libre al usuario recién registrado. */
    public function asignarSensor(int $idNodo, int $idUsuario): bool;

    /**
     * Busca un nodo por su identidad BLE (uuid del beacon + major).
     *
     * @return array{
     *   id_nodo: int,
     *   nombre: string,
     *   estado: string,
     *   activo: bool,
     *   id_usuario: ?int,
     *   id_contaminante: int,
     *   ultima_comunicacion: ?string,
     *   contaminante: string,
     *   unidad: string
     * }|null
     */
    public function buscarNodoPorIdentidad(string $uuid, int $major): ?array;

    /** Inserta una medición y devuelve su id. */
    public function insertarMedicion(
        int $idNodo,
        int $idContaminante,
        float $valor,
        ?float $valorCalibrado,
        ?int $minorBruto,
        string $fechaHora,
        float $latitud,
        float $longitud
    ): int;

    /** Último valor calibrado de un nodo/contaminante (para el EMA). */
    public function ultimaCalibrada(int $idNodo, int $idContaminante): ?float;

    /** Busca una medición por la clave única (nodo, contaminante, fecha). */
    public function buscarMedicionIdPorClave(
        int $idNodo,
        int $idContaminante,
        string $fechaHora
    ): ?int;

    /** Actualiza la última comunicación del nodo tras una ingesta. */
    public function actualizarUltimaComunicacion(int $idNodo, string $fechaHora): void;

    /**
     * Quita el portador de un nodo, solo si pertenece a ese usuario.
     *
     * @return bool true si el nodo estaba vinculado a ese usuario y se liberó
     */
    public function desasignarSensor(int $idNodo, int $idUsuario): bool;

    /**
     * Datos completos de un nodo para el editor del administrador.
     *
     * @return array{
     *   id_nodo: int, uuid: string, major: int, nombre: string,
     *   id_contaminante: int, id_usuario: ?int, estado: string,
     *   activo: bool, ultima_comunicacion: ?string
     * }|null
     */
    public function buscarNodoAdmin(int $idNodo): ?array;

    /** Crea un nodo y devuelve su id_nodo. */
    public function crearNodo(
        string $uuid,
        int $major,
        string $nombre,
        int $idContaminante,
        ?int $idUsuario,
        string $estado,
        bool $activo
    ): int;

    /** Actualiza los datos editables de un nodo (no cambia uuid/major). */
    public function actualizarNodo(
        int $idNodo,
        string $nombre,
        int $idContaminante,
        ?int $idUsuario,
        string $estado,
        bool $activo
    ): bool;

    /** Baja lógica del nodo (activo = FALSE). */
    public function desactivarNodo(int $idNodo): bool;

    /**
     * Catálogo de contaminantes para los formularios de administración.
     *
     * @return list<array{id_contaminante: int, nombre: string, unidad_medida: string}>
     */
    public function listarContaminantes(): array;

    /** Borra una medición concreta (dato erróneo). */
    public function eliminarMedicion(int $idMedicion): bool;

    /**
     * Última medición de cada estación oficial activa.
     *
     * @return list<array{
     *   id_estacion: int, nombre: string, fuente: string,
     *   latitud: float, longitud: float, contaminante: string, unidad: string,
     *   valor: float, categoria: string, color: string, fecha_hora: string
     * }>
     */
    public function puntosOficiales(): array;

    /**
     * Detalle de una estación oficial (última medición + histórico).
     *
     * @return array{
     *   id_estacion: int, nombre: string, fuente: string,
     *   latitud: float, longitud: float, contaminante: string, unidad: string,
     *   actual: array{valor: float, categoria: string, color: string, fecha_hora: string}|null,
     *   historial: list<array{fecha_hora: string, valor: float, categoria: string, color: string}>
     * }|null
     */
    public function detalleEstacionOficial(int $idEstacion, int $limite): ?array;

    /**
     * Listado de nodos para el panel admin (estado y ultima comunicacion).
     *
     * @return list<array{
     *   id_nodo: int,
     *   nombre: string,
     *   estado: string,
     *   ultima_comunicacion: ?string,
     *   latitud: ?float,
     *   longitud: ?float,
     *   portador: string
     * }>
     */
    public function listarEstadoNodos(): array;

    /**
     * Mediciones dentro de un radio (km) alrededor de un punto y en un rango de fechas.
     *
     * @return list<array{
     *   id_medicion: int,
     *   id_nodo: int,
     *   nombre_nodo: string,
     *   contaminante: string,
     *   unidad: string,
     *   valor: float,
     *   categoria: string,
     *   color: string,
     *   fecha_hora: string,
     *   latitud: float,
     *   longitud: float,
     *   distancia_m: float
     * }>
     */
    public function medicionesInforme(
        float $latitud,
        float $longitud,
        float $radioKm,
        ?string $desde,
        ?string $hasta,
        int $limite
    ): array;
}