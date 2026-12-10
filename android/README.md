# Build para Android

Aplicación personal Android 8 o posterior. La página y sus recursos se incluyen en el APK para uso sin conexión. YouTube necesita internet y abre en el navegador.

## Sonido con pantalla bloqueada

Los descansos se sincronizan con AlarmManager.setAlarmClock, mediante PendingIntent y un BroadcastReceiver. Android programa el aviso fuera del ciclo de vida de la WebView. Al terminar, un servicio de reproducción breve reproduce tres pitidos usando USAGE_ALARM, con una notificación visible y un bloqueo de CPU de hasta diez segundos. No se mantiene un servicio activo durante todo el entrenamiento.

Pausar, reiniciar, completar el ejercicio, silenciar, cambiar de ejercicio o finalizar el día cancela o vuelve a programar los avisos correspondientes. Al volver a abrir la app, el contador se calcula por la hora de finalización. No se repite el sonido web cuando ya está a cargo de Android.

Se requieren notificaciones (Android 13+) y Alarmas y recordatorios (Android 12+). El estado se comprueba en la app. El modo No molestar, el volumen multimedia, la detención forzada y ciertas restricciones del fabricante pueden impedir el sonido. La app ofrece una prueba a diez segundos para verificarlo en cada teléfono. Reiniciar el teléfono restaura únicamente alarmas aún futuras.

## Datos

Los datos de la página y de la app se guardan por separado. Exporta un JSON en la web e impórtalo en la app mediante el selector de documentos de Android. La clave de almacenamiento sigue siendo rutina-progresiva-6-dias:v2. No se envían registros de entrenamiento a un servidor.

## Compilación y verificación

Desde la raíz: `node scripts/prepare-android.mjs` y, con JDK 17, Android SDK 35 y Gradle 8.11.1, `gradle -p android assembleDebug lintDebug`. Las pruebas instrumentadas verifican el inicio del reproductor con la pantalla apagada y la cancelación al silenciar. La prueba en un emulador no sustituye probar el volumen y las restricciones del teléfono real.

La compilación automática publica Build.apk en la versión android-v1.0.2 de GitHub únicamente después de compilar y pasar las pruebas. Es una compilación personal firmada con certificado de desarrollo. Para una futura distribución comercial o actualizaciones continuas deberá configurarse y conservarse una clave privada de firma estable.

## Fuentes técnicas

- https://developer.android.com/develop/background-work/services/alarms
- https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- https://developer.android.com/develop/ui/views/layout/webapps/load-local-content

Build 1.0.2: descanso entre máquinas automático al completar tres series si quedan ejercicios; dos grupos de cuatro pitidos mediante audio multimedia, siguiendo la salida seleccionada de Android (audífonos/celular). Prueba en tu dispositivo con y sin audífonos.
