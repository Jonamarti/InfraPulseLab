# InfraPulseLab

Laboratorio de señales infrarrojas y mando universal Android, local y sin conexión a internet.

## 0.2.0 — primer catálogo de TV

- Perfiles candidatos Samsung32, LG NEC y Sony SIRC12 con controles de consumo habituales.
- Selección manual de marca, prueba de encendido y confirmación persistente por el usuario.
- Generación NEC estándar/extendido, Samsung32, SIRC12 y RAW, con portadora configurable.
- Barridos de frecuencias y comandos NEC por lotes limitados (512 tramas), cancelación y selección de resultados recientes.
- Perfil Vela SC5515 con cuatro botones asignables y persistentes; sus códigos originales siguen por identificar.
- Consulta de rangos del hardware; sin transmisión si Android no declara compatible la portadora.

Los perfiles TV son candidatos, no una garantía de compatibilidad universal. El móvil transmite, no recibe ni detecta respuestas automáticamente. Las pulsaciones son individuales; no se implementa todavía la repetición al mantener pulsado ni macros. No admite RF ni Bluetooth. Las búsquedas de códigos NEC deben hacerse solo con aparatos propios, aislados de otros receptores. No hay códigos de servicio ni de restauración de fábrica en el catálogo.

## Compilación

JDK 17, Gradle 8.9, Android SDK 35. Android mínimo 6.0 (API 23).
No se incluye el binario del wrapper; el CI instala la versión indicada.

    bash tests/run.sh
    gradle :app:assembleDebug :app:lintDebug

APK de depuración: app/build/outputs/apk/debug/app-debug.apk. GitHub Actions ejecuta las pruebas, compila, analiza con lint y publica el artefacto InfraPulseLab-debug. No es una versión de distribución firmada.

## Validación física

1. Abrir la aplicación y comprobar los rangos de frecuencia que informa Android.
2. En TV, seleccionar el perfil, apuntar el móvil al receptor y probar encendido o volumen.
3. Confirmar solo si se observa una respuesta. Probar individualmente el resto de botones.
4. Si el perfil no responde, probar otro perfil compatible o recurrir al laboratorio.
5. Para Vela, empezar por candidatos NEC a 38 kHz si el teléfono lo admite. Detener al observar una reacción, seleccionar la señal y repetirla antes de asignarla.

La frecuencia configurada es la portadora de modulación, no la longitud de onda óptica. Android limita cada trama a menos de dos segundos.

## Referencias

Los encoders se implementan de forma independiente. Los códigos de consumo seleccionados son datos de interoperabilidad contrastados con referencias públicas; no se incorpora ninguna base de datos de terceros completa.
- Android ConsumerIrManager: https://developer.android.com/reference/android/hardware/ConsumerIrManager
- Samsung32: https://github.com/Arduino-IRremote/Arduino-IRremote/blob/master/src/ir_Samsung.hpp
- Samsung TV: https://github.com/iwanders/IR_control/blob/master/ir_control/codes/samsung_tv.txt
- LG TV: https://gist.github.com/ledoge/ab78723efdaa00e6815e30d1792790fd y https://github.com/kylxbn/infrared-codes
- Sony SIRC: https://www.sbprojects.net/knowledge/ir/sirc.php
- Sony TV: https://www.benryves.com/uploads/files/bbcbasic/manual/Appendix_SIRCS_Command_and_Device_Codes.htm

## Siguientes pasos

- Verificación del APK en CI y pruebas físicas.
- Identificar las cuatro señales del Vela.
- RC5, RC6, Kaseikyo; catálogo por modelo con procedencia y licencia.
- Perfiles personalizados, importación/exportación, asistente de búsqueda y macros.
- Posible integración con AsistenteDomestico.

Licencia del proyecto pendiente de decisión.

### Biblioteca local «Mis mandos» (primer corte, issue #2)

Abre **Mis mandos**, pulsa **Crear mando vacío**, elige un nombre y de 1 a 16 botones, y confirma con **Guardar**. La lista muestra los botones y si tienen una señal guardada; en este corte los mandos nuevos no tienen ninguna. Cancelar el diálogo o abrir la biblioteca no crea un mando ni transmite. La edición y asignación aún no están disponibles en esta pantalla.

El archivo de biblioteca se guarda por separado de los perfiles TV/Vela. Si no puede leerse o es inválido, no hay opción de sobrescribirlo desde esta pantalla. Ante conflicto o error de guardado, revisa la lista antes de intentar guardar otra vez.

Prueba manual pendiente en Android (sin utilizar el emisor): abre la biblioteca en un perfil de prueba, cancela un alta y verifica que no cambia la lista; crea un mando de cuatro botones, cierra y vuelve a abrir la app para comprobarlo; valida que las pantallas TV/Vela no hayan cambiado. Repite con portadora no disponible o en un dispositivo sin emisor; la biblioteca no lo requiere. Esta prueba no valida emisión, recepción ni aparatos.
