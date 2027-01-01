# Catálogo de paquetes

`catalogo.json` sigue el contrato §5 (`docs/CONTRATOS.md`): solo `version` y `entradas` (`paquete`, `categoria`, `accion`, `motivo`, `fuente`).
Sale de [TvBox_Optimizado](https://github.com/jtapiaa22/TvBox_Optimizado): el prompt y las notas de cada caja en `devices/`.
Criterios en `docs/DECISIONES.md` (D-13). Subí `version` cada vez que cambie el contenido (HU-14 lo usa para actualizar).

| Categoría | Qué hace la app |
|---|---|
| `CRITICO` | No se puede seleccionar; el `Ejecutor` rechaza cualquier acción. Dos casos: el núcleo del sistema y las apps que instala la optimización. |
| `MALICIOSO` | Arriba en rojo, acción sugerida `DESINSTALAR_USUARIO0`. |
| `BLOAT` | Acción sugerida `DESACTIVAR`. |
| `PREGUNTAR` | Depende del cliente (voz, actualizaciones, pendrives, cast, servicio del operador): el técnico decide. |
