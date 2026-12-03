# Lanzador XMB de PSP — versión 0.3.0

Prototipo de lanzador Android inspirado en la interfaz XMB de PSP. El proyecto está escrito en Kotlin y usa vistas Android ligeras; no incorpora bibliotecas nativas propias.

## Novedades de 0.3.0

- Administrador de temas en una pantalla independiente.
- Lista de temas instalados con autor, versión y muestra de colores.
- Aplicar un tema o eliminarlo con confirmación.
- Importar paquetes `.xmbtheme` desde el almacenamiento del dispositivo.
- Personalización básica: ondas del XMB o fondo estático incluido en el tema.
- Personalización avanzada: sonidos, información de compatibilidad y restablecimiento.
- Instalación más segura al actualizar un tema que ya existe: se conserva una copia de respaldo durante el reemplazo.
- Los sonidos personalizados del tema anterior se descargan al cambiar de tema.
- Interfaz y documentación del proyecto en español.

## Estado real de las funciones

| Función | Estado |
|---|---|
| Interfaz XMB inspirada en PSP | Prototipo funcional |
| Navegación táctil y teclado | Implementada |
| Administrador de temas | Implementado |
| Importación `.xmbtheme` | Implementada con validación básica |
| Colores del tema | Implementados |
| Fondo estático del tema | Implementado |
| Ondas del XMB | Dibujadas, todavía estáticas |
| Sonidos OGG de un tema | Carga básica implementada |
| Editor visual de temas | Pendiente |
| Iconos personalizados | Pendiente |
| Fuentes personalizadas | Declaradas, todavía no aplicadas |
| Animaciones personalizadas | Declaradas, todavía no aplicadas |
| PTF / CTF | No compatibles todavía |
| Biblioteca de juegos y asociación automática de emuladores | Pendiente |

**Importante:** detectar un archivo `.PTF` o `.CTF` no significa que el lanzador pueda leerlo. Esta versión no interpreta, convierte ni aplica esos formatos. Tampoco incluye firmware, BIOS, ROMs ni juegos.

## Crear un paquete `.xmbtheme`

Crea una carpeta con `manifest.json` y los recursos que quieras incluir. Después comprímela como ZIP y cambia la extensión a `.xmbtheme`.

Ejemplo de `manifest.json`:

```json
{
  "id": "sonic_blue",
  "name": "Sonic Blue",
  "author": "Tu nombre",
  "version": 1,
  "background": "fondos/principal.webp",
  "animation": { "type": "waves", "enabled": true, "speed": 0.7 },
  "colors": {
    "primary": "#168BEA",
    "secondary": "#061A45",
    "text": "#FFFFFF"
  },
  "sounds": {
    "move": "sonidos/mover.ogg",
    "select": "sonidos/aceptar.ogg",
    "back": "sonidos/volver.ogg"
  },
  "fonts": { "main": "fuentes/principal.ttf" }
}
```

El identificador solo puede contener letras, números, guion y guion bajo. Los recursos declarados deben existir dentro del paquete. El tamaño del paquete está limitado a 20 MB y la extracción a 40 MB. No uses rutas absolutas ni segmentos `..`.

## Requisitos para compilar

- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.7.3
- Gradle 8.9

Abre el proyecto en Android Studio y ejecuta la tarea `assembleDebug`. También puedes subir el proyecto a GitHub y ejecutar el flujo de compilación incluido en `.github/workflows/build-apk.yml`.

El APK de depuración se genera en `app/build/outputs/apk/debug/app-debug.apk`.

## Compatibilidad

El código de la aplicación está escrito en Kotlin/Java y no contiene bibliotecas nativas propias, así que no está atado a una arquitectura ARM concreta. La compatibilidad final depende de la versión de Android y de las capacidades del dispositivo. Los emuladores externos tienen requisitos independientes.

## Próximas etapas

1. Vista previa visual completa antes de aplicar un tema.
2. Editor visual para crear y modificar temas.
3. Ondas animadas con controles de velocidad.
4. Iconos personalizados y tipografías compatibles.
5. Biblioteca de juegos, escaneo de carpetas e importación manual.
6. Asociación de consolas con emuladores instalados.

Los identificadores técnicos y nombres de archivos se mantienen en inglés cuando Android o Gradle los requieren; los textos de uso y la documentación están en español.
