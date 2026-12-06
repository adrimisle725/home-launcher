# Home Launcher

Launcher Android en español. Proyecto Kotlin + Gradle.

## Incluido en esta compilación
- Se puede seleccionar Home Launcher como app de inicio desde sus ajustes o desde el selector oficial de Android.
- Pantalla de inicio y cajón de aplicaciones separados; búsqueda arriba, lista A-Z, Z-A, más usadas y más recientes.
- Ajuste para añadir automáticamente a Inicio las apps recién instaladas.
- Tres accesos rápidos configurables.
- Arrastrar una app del cajón a Inicio; icono también queda en el cajón. Apps, archivos e imágenes pueden añadirse como accesos.
- Carpetas con nombre y selección de apps, páginas de Inicio que se crean al deslizar o al llevar un icono/widget al borde.
- Fondos de inicio y cajón separados; imagen de bloqueo mediante API de Android. Selector de fondos animados del sistema.
- Buscador de widgets del sistema agrupados por app, etiqueta/tamaño inicial, confirmación y alojamiento en pantalla de inicio o cajón. Widgets redimensionables y arrastrables; gesto de dos dedos para ajustar/girar cuando el widget lo permita.

## Incluido en v4
- Ajustes separados de tamaño/columnas de iconos en Inicio y cajón; tres accesos rápidos; ajuste para añadir automáticamente apps recién instaladas.
- Páginas infinitas con deslizar, creación manual y movimiento de accesos/widget hacia páginas siguientes. Carpetas independientes en Inicio y cajón.
- Fondos normales separados, tres animaciones de color para Inicio y cajón y selector de fondos del sistema; bloqueo a través de WallpaperManager.
- Widgets seleccionables por app, buscables y etiquetados con índice/tamaño; alojamiento en Inicio y lista del cajón, flujo de permiso/configuración, controles de tamaño, rotación y movimiento entre páginas.
- Archivos persistentes como iconos de Inicio, búsqueda y animación al lanzar apps.

## Límites de Android
- El permiso de acceso a todas las apps y el de alojamiento de widgets los gestiona Android. Algunos fabricantes no permiten widgets dentro de un cajón de terceros.
- Los gestos de movimiento, giro y redimensionado se implementan en el launcher, pero cada proveedor de widgets puede limitar su propia interfaz, tamaño mínimo o respuesta al gesto.
- Fondos animados personalizados son animaciones propias de la app; el fondo animado del sistema es una preferencia global y no puede diferir por pantalla.
- Los fondos de bloqueo y elección del launcher predeterminado requieren aprobación del sistema.
- Compilado en GitHub Actions; no probado en un dispositivo físico.
