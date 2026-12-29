# Auto.3D

Juego móvil de autos 3D sobre una plataforma de bloques que se derrumban.

## APK

Cada push a `main` inicia la compilación del APK de depuración. También se
puede iniciar manualmente desde **Actions → Crear APK → Run workflow**. Al
terminar, descarga `Auto3D-apk` en los artefactos de la ejecución.

El juego carga Three.js desde cdnjs, así que necesita conexión a internet al
abrirse. La clave de administrador del garaje está dentro del cliente y no es
un mecanismo de seguridad.
