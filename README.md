# Auto.3D

Juego móvil de autos 3D sobre una plataforma de bloques que se derrumban.

## APK

Cada push a `main` inicia la compilación del APK de depuración. También se
puede iniciar manualmente desde **Actions → Crear APK → Run workflow**. Al
terminar, descarga `Auto3D-apk` en los artefactos de la ejecución.

El juego carga Three.js desde cdnjs, así que necesita conexión a internet al
abrirse. La clave de administrador del garaje está dentro del cliente y no es
un mecanismo de seguridad.

## Partida por Wi-Fi

Dos teléfonos con la versión Android del juego pueden jugar en la misma red
Wi-Fi. En el teléfono anfitrión, elige **Crear partida por Wi-Fi** y comparte
la IP que aparece en pantalla. En el otro teléfono, escribe esa IP y pulsa
**Unirme a partida**. El anfitrión debe mantener el juego abierto; ambos
teléfonos deben poder comunicarse entre sí por el puerto TCP `8765`. Algunas
redes públicas bloquean esa comunicación entre dispositivos.
