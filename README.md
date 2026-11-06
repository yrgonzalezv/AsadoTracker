# AsadoTracker

App Android (Kotlin) para monitorear la temperatura de una parrilla con dos teléfonos conectados por Bluetooth.
Evaluación sumativa Unidad 2 · TI3042 Aplicaciones Móviles para IoT.

## Cómo funciona

| Teléfono | Rol | Qué hace |
|---|---|---|
| A | **Sensor** (simula el dispositivo IoT) | Genera la temperatura cada 1,5 s y la envía por Bluetooth |
| B | **Monitor** | Recibe la temperatura, la muestra en el tacómetro, la guarda en Firebase y puede cambiar el corte del Sensor (control remoto) |

Sin conexión, la pantalla de monitoreo funciona en modo local (simulación) para poder probar en un solo teléfono.

## Decisiones de diseño (Pasos 1 y 2 de la guía)

- **Comunicación: Bluetooth Classic (RFCOMM).** No depende de la red del lugar (el WiFi de una sala puede aislar dispositivos entre sí), tiene alcance suficiente (~10 m) y bajo consumo, y el enlace queda autenticado y cifrado por el emparejamiento.
- **Autenticación y datos: Firebase Realtime Database (nube).** Los usuarios, el historial de asados y las lecturas de temperatura se guardan en la nube, por lo que se pueden consultar desde cualquiera de los dos teléfonos, en tiempo real y con conexión TLS gestionada por el SDK.
- **Herramientas:** Android Studio, Kotlin, corrutinas + Flow, RecyclerView, Canvas (vistas personalizadas), Firebase Realtime Database.

## Seguridad (criterio 2.1.3, lineamientos ISO/IEC 27400)

- Contraseñas nunca en texto plano: PBKDF2-HMAC-SHA256 (120.000 iteraciones) con sal aleatoria por usuario y comparación en tiempo constante.
- Bloqueo de 30 s tras 5 intentos fallidos de login; mensajes de error genéricos.
- Validación de RUT (módulo 11), correo y política de contraseña (mín. 8 caracteres con letras y números).
- Control de acceso: cada pantalla exige sesión activa y cada consulta filtra por el usuario; la sesión vive solo en memoria.
- Reglas de Firebase (`database.rules.json`): sin lectura/escritura en la raíz, usuarios y correos no se pueden sobrescribir y los asados se validan por estructura. El RUT se valida con una lista blanca antes de usarlo como clave.
- Bluetooth: sockets seguros, solo dispositivos emparejados, mensajes de máximo 64 caracteres y validados con lista blanca (rangos de temperatura y cortes permitidos).
- Permisos mínimos (`BLUETOOTH_CONNECT`), `allowBackup=false`, tráfico en claro deshabilitado.

## Configurar Firebase (una sola vez)

1. En [Firebase Console](https://console.firebase.google.com) crea un proyecto y agrega una app Android con el paquete `com.example.asadotracker`.
2. Descarga el `google-services.json` real y **reemplaza** el archivo `app/google-services.json` (el que viene en el proyecto es solo una plantilla).
3. En *Build > Realtime Database* crea la base de datos y, en la pestaña *Reglas*, pega el contenido de `database.rules.json` y publica.
4. Sincroniza Gradle en Android Studio y ejecuta la app.

## Cómo probar (2 teléfonos físicos con Android 8.0+)

1. Instala la app en ambos teléfonos y empareja uno con el otro en **Ajustes > Bluetooth**.
2. En ambos: crear cuenta (RUT válido, ej. `12.345.678-5`) e iniciar sesión.
3. Teléfono A: **Conectar Dispositivos > Modo Sensor** → **Abrir Monitor** (dejar la pantalla encendida).
4. Teléfono B: **Conectar Dispositivos > Modo Monitor** → tocar el teléfono A → **Abrir Monitor**.
5. En B cambia el corte (Vacío / Costillar / Entraña): el Sensor cambia de rango.
6. En B pulsa **Finalizar y Guardar** y revisa **Historial** y **Estadísticas**.

## Pruebas de funcionamiento (Paso 3)

| Prueba | Resultado esperado |
|---|---|
| Registro con RUT/correo repetido | Rechazado con mensaje (verificado contra Firebase) |
| Registro correcto | El usuario aparece en Realtime Database bajo `usuarios/{rut}` con sal y hash, sin contraseña en texto plano |
| Login con contraseña incorrecta ×5 | Bloqueo de 30 s |
| Login correcto | Entra al menú |
| Conexión Sensor ↔ Monitor | Estado «conectado» en ambos teléfonos |
| Cambio de corte desde el Monitor | El Sensor actualiza el corte y su rango |
| Apagar Bluetooth / cerrar el Sensor | Aviso «Conexión Bluetooth cerrada» y la app sigue en modo local |
| Finalizar y Guardar | El asado aparece en Firebase (`asados/` y `lecturas/`), en Historial y en Estadísticas |
| Sin internet | Mensaje «No se pudo conectar con Firebase» y las lecturas no se pierden |
| Cerrar sesión y volver a abrir | Pide login de nuevo |
