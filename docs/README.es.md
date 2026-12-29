# Dark App Tools

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · Español

Dark App Tools es un módulo Xposed no oficial que añade modo oscuro a Sesame, povo y UgreenConnect. Para cada aplicación puedes activar o desactivar los cambios de apariencia y elegir entre **Seguir el tema del dispositivo**, **Siempre oscuro** o **Apariencia clara original**.

**Requisitos:** Android 15 (API 35) o posterior, un dispositivo ARM de 64 bits (`arm64-v8a`) y un framework compatible con Xposed API 102, como Vector o NPatch. No hace falta instalar ninguna otra aplicación de Android Mods Tools.

## Instalación y actualizaciones

Puedes instalar o actualizar usando el APK de lanzamiento firmado desde [GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) o a través de [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager). A partir de la versión 0.3.0, las actualizaciones normales se instalan encima conservando tus ajustes. Si utilizas la versión 0.2.x o anterior, lee los pasos de migración más abajo antes de desinstalar la versión antigua.

### Uso con Vector

1. Activa Dark App Tools en Vector y añade al alcance (scope) las aplicaciones cuya apariencia quieras modificar.
2. Abre la pestaña de cada aplicación objetivo en Dark App Tools, activa los cambios de apariencia y elige un tema.
3. Pulsa **Información de la aplicación objetivo**, fuerza la detención de la aplicación objetivo y vuelve a abrirla. No es necesario reiniciar el dispositivo ni SystemUI.

No hace falta volver a activar el módulo tras una actualización normal. Cada vez que cambies los ajustes de apariencia de una aplicación objetivo o el tema del dispositivo, fuerza la detención y vuelve a abrir la aplicación objetivo. Para restaurar los colores originales, desactiva los cambios de apariencia o selecciona **Apariencia clara original**.

### Uso con NPatch (sin root)

Probado con [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0) (API 102). No requiere root ni Shizuku.

**Android rechaza las actualizaciones encima de un APK firmado con un certificado distinto.** Si necesitas desinstalar la aplicación original, haz antes una copia de seguridad de los ajustes y datos de dispositivos importantes. [Guía de instalación de NPatch](https://npatch.nkbe.top/en/guide/usage)

1. Instala la versión firmada de Dark App Tools.
2. Parchea la aplicación objetivo en NPatch usando el modo Local y añade Dark App Tools a su lista de módulos. En modo Integrado (Integrated), incrusta la misma versión de Dark App Tools.
3. Instala la aplicación parcheada, elige un tema en Dark App Tools y vuelve a abrir la aplicación objetivo.

En modo Local se verificaron las pantallas iniciales de Sesame 3.0.266 y povo 1.72.0-JP. La compilación de Google Play de UgreenConnect 1.6.0.6 cargó el módulo en modo Integrado, pero la aplicación se detuvo en su propia comprobación de licencia en el emulador.

## Aplicaciones compatibles y cambios de apariencia

El módulo adapta fondos, texto, iconos monocromos e iconos de interfaz integrados verificados al modo oscuro, conservando los colores con significado funcional como los indicadores rojo y verde azulado del estado de dispositivos en Sesame y los acentos amarillos de povo.

| Aplicación | Versiones verificadas | Ajustes principales |
| --- | --- | --- |
| Sesame | 3.0.266 (versionCode 906, 951, 956, 978) | Campo de búsqueda, barras del sistema superior e inferior y pantalla de inicio. En WebView, la barra de estado y el fondo de la ventana de borde a borde coinciden con el fondo de la página. |
| povo | 1.71.0-JP, 1.72.0-JP | El fondo opaco del perfil hace más legibles los elementos, las flechas blancas y los iconos de edición de dirección y pago. En la lista de notificaciones, las nuevas filas se recolorean antes de aparecer al desplazarse. |
| UgreenConnect | 1.6.0.6 (69), 1.7.0.9 (78) | Lista de dispositivos, salida de puertos del cargador, Mi página y las pantallas de idioma, gestión de permisos, privacidad, comentarios e información de la aplicación que se abren desde ella. |

Las pruebas en un dispositivo físico con Android 17 cubrieron las pantallas de inicio de Sesame y povo 1.71.0-JP, la lista de paquetes adicionales (toppings) y el perfil de povo, el desplazamiento de la lista de notificaciones y la restauración de los colores originales al desactivar el módulo. En el mismo dispositivo también se verificaron la lista de dispositivos, Mi página y la salida de puertos del cargador en UgreenConnect 1.6.0.6. El código de renderizado de povo 1.72.0-JP se cotejó con el APK oficial.

**Las pantallas de inicio de Sesame y UgreenConnect** las dibuja Android antes de que arranquen las aplicaciones. Tras cambiar el tema, abre la aplicación una vez para ver los nuevos colores de la pantalla de inicio en el siguiente lanzamiento. Antes de quitar UgreenConnect del alcance de Vector, desactiva los cambios de apariencia y ábrela una vez para restaurar también los colores originales de su pantalla de inicio.

## Pantalla de ajustes y licencias

La pantalla de ajustes de Dark App Tools es compatible con los 10 idiomas y utiliza un tema azul estándar de Material 3 (DayNight) que alterna entre modo claro y oscuro. En la pestaña **Configurar / Acerca de** encontrarás las siguientes opciones e información:

- **Material You** (activado de forma predeterminada en dispositivos compatibles) aplica los colores del fondo de pantalla mediante Dynamic Color a la pantalla de ajustes y a la vista previa de colores en cada pestaña de aplicación. Si está desactivado o el dispositivo no es compatible, se usa el tema azul estándar. Las vistas previas son muestras de color.
- **Licencias de código abierto** abre un catálogo a pantalla completa con secciones separadas para la aplicación y las bibliotecas de código abierto. Usa la barra de búsqueda para filtrar por nombre, ID, tipo de licencia o versión. En la vista de detalles puedes alternar entre **Texto de la licencia** y **Atribuciones** cuando haya avisos disponibles, y pulsar **Copiar** para copiar el texto mostrado.
- **Iniciar automáticamente tras arrancar el dispositivo** (activado de forma predeterminada) prepara los ajustes tras el primer desbloqueo. Si se guarda desactivado, ese estado se conserva y los ajustes siguen estando disponibles bajo demanda al abrir cada aplicación objetivo. El inicio automático solo restaura las funciones ya configuradas y no modifica interruptores, permisos ni restricciones con la pantalla bloqueada.

Toda inicialización que use ajustes o resultados de análisis en caché espera al primer desbloqueo tras arrancar el dispositivo. Volver a bloquear la pantalla no repite la inicialización. El desbloqueo se detecta mediante el evento del sistema sin añadir servicios persistentes ni sondeos periódicos, manteniendo intactos el ahorro de energía y la seguridad con la pantalla apagada.

## Idiomas compatibles

La aplicación admite 10 idiomas:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Puedes cambiar el idioma de visualización desde el selector interno de la aplicación (idioma del sistema más los 10 idiomas) o desde la configuración de idioma por aplicación de Android 13 y posteriores (`locales_config.xml`).

## Compatibilidad tras actualizaciones y protección contra fallos

**Tras actualizar una aplicación objetivo**, abre Dark App Tools una vez para completar la preparación y luego vuelve a abrir la aplicación objetivo. Puedes comprobar el **Estado del módulo** en la pestaña de la aplicación correspondiente.

- **Las comprobaciones de compatibilidad** usan DexKit para analizar el código de renderizado del APK base y los Split APKs. Dark App Tools guarda los resultados en caché por separado para cada aplicación objetivo en su propio almacenamiento y los reutiliza mientras no cambie la configuración.
- **En versiones más recientes de las aplicaciones objetivo**, los ajustes de pantallas como el WebView de Sesame y Mi página de UgreenConnect siguen aplicándose siempre que coincida su estructura. UgreenConnect restablece la conexión con los ajustes tras actualizarse y aplica los colores elegidos a las pantallas estándar. No existe un límite superior fijo de versión de Android, pero el módulo detiene cualquier función cuyo objetivo no pueda identificarse de forma única. No se garantiza la compatibilidad con todas las actualizaciones del sistema operativo o de las aplicaciones.

### Protección contra fallos (CrashGuard)

Tras **tres fallos confirmados en dos minutos** en la misma aplicación, CrashGuard suspende los cambios de apariencia únicamente para esa aplicación. Los cierres normales y las recargas manuales no cuentan.

- Para **quitar la protección manualmente**, pulsa **Limpiar protección** en la pestaña de la aplicación afectada y vuelve a abrirla.
- La protección se **elimina automáticamente** cuando cambia la versión del módulo o de la aplicación objetivo, o cuando una actualización del sistema cambia `Build.FINGERPRINT`.

## Migración desde 0.2.x o el antiguo Sesame UI Tools

La versión 0.3.0 y posteriores usan el nombre de paquete `net.ryuya_dev.darkapps`. Android lo instala de forma independiente respecto a `dev.ryuya.sesameui` usado hasta 0.2.x, por lo que es necesario migrar los ajustes.

1. Instala el nuevo APK de lanzamiento firmado manteniendo instalada la versión anterior.
2. Transfiere manualmente el estado activado y el tema de Sesame y povo, así como el idioma de Dark App Tools. Si dispones de root y ADB, también puedes usar la herramienta auxiliar de la [guía de migración (en japonés)](migration.md) para hacer copia de seguridad, migrar y verificar los ajustes.
3. Desactiva el módulo antiguo en Vector y activa el nuevo módulo Dark App Tools.
4. Fuerza la detención y vuelve a abrir Sesame y povo, y comprueba su apariencia y el **Estado del módulo**.
5. Tras confirmar que la nueva versión funciona correctamente, desinstala solo el módulo antiguo. Las aplicaciones originales de Sesame y povo siguen siendo necesarias.

## Limitaciones y privacidad

El módulo no cubre todas las pantallas ni todas las implementaciones de dibujo personalizado. No invierte de forma indiscriminada fotos, vídeos, banners publicitarios ni códigos QR. Las fotos y el contenido web pueden conservar zonas claras. Los colores web también dependen de Android System WebView y de la propia página. Los navegadores externos y otras aplicaciones quedan fuera del alcance del módulo.

La aplicación de ajustes carece de permiso de red, no envía telemetría ni muestra anuncios. Los ajustes, los resultados de compatibilidad y el estado de la protección contra fallos permanecen en el dispositivo. El módulo no añade ni modifica controles de dispositivos, compras ni gestión de contratos. Es un proyecto no oficial sin afiliación con CANDY HOUSE ni con KDDI.

## Archivos de lanzamiento y especificaciones de compilación

Cada lanzamiento en GitHub incluye el APK firmado, un archivo ZIP con el código fuente del commit correspondiente, SHA256SUMS y los resultados de verificación de firma. Dark App Tools se distribuye bajo la [MIT License](../LICENSE).

- Configuración de compilación: `minSdk 35`, `targetSdk 37`, `compileSdk 37.2` y Android SDK Build Tools `37.0.0`.
- **Para reducir el tamaño del APK**, la compilación incluye bibliotecas nativas solo para `arm64-v8a` y traducciones únicamente para los 10 idiomas admitidos. R8 reduce el código y elimina recursos sin usar y metadatos innecesarios.
- **Las bibliotecas JNI** se almacenan sin compresión para cargarlas directamente desde el APK. DexKit intenta primero el cargador estándar (`System.loadLibrary`), después el `nativeLibraryDir` del módulo y por último `lib/<abi>/libdexkit.so` dentro del APK.

[Arquitectura y registros de validación (en japonés)](development.md) · [Entorno de compilación](build-environment.md) · [Procedimientos de lanzamiento (en japonés)](releasing.md)
