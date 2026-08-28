# DigitalBook

App de notas minimalista para tablets Android, hecha en Kotlin + Jetpack Compose.

## Uso

- **Abrir la app**: aparece una página en blanco, sin botones ni menús.
- **Dibujar/escribir**: usa el lápiz/stylus (S-Pen u otro) directamente sobre la página.
- **Cambiar de página**: desliza con el dedo hacia la izquierda para pasar a la
  siguiente página (se crea automáticamente si no existe), con una animación
  de paso de página estilo cuaderno. Desliza hacia la derecha para volver.
- **Herramientas**: doble toque con el dedo en cualquier parte de la pantalla
  muestra un pequeño botón flotante con lápiz y borrador (esquina inferior
  derecha). Toca una herramienta para seleccionarla; el menú se oculta solo.
- Las notas se guardan automáticamente en el almacenamiento privado de la app.

## Notas técnicas

- El dibujo distingue el tipo de puntero: **stylus = dibujar/borrar**,
  **dedo = navegar** (deslizar entre páginas, doble toque para el menú). Esto
  evita conflictos entre escribir y pasar de página.
- El borrador usa `BlendMode.Clear` sobre una capa offscreen, por lo que borra
  píxeles de verdad en vez de "tapar" con blanco.
- Persistencia simple en un archivo JSON (`notebook.json`) en el almacenamiento
  privado de la app (sin permisos ni servidores).

## Compilar

Abre la carpeta del proyecto en Android Studio (Iguana o más reciente) y deja
que sincronice Gradle, o desde una terminal:

```
./gradlew assembleDebug
```

El APK de depuración queda en `app/build/outputs/apk/debug/app-debug.apk`,
listo para instalar en la tablet (`adb install -r app-debug.apk`).
