******

### Historial de versiones

******

# v1.9.0

###### 2026/11/30

* `Función` Con 3-Macaw Speech instalado, al tocar el micrófono se dicta en directo en el cuadro de entrada en lugar de abrir la pantalla del reconocedor: el texto que aún no es definitivo aparece en gris, cada frase se vuelve definitiva tras una pausa y la escucha continúa, así que puedes decir varias frases seguidas; termina cuando vuelves a tocar el micrófono (mientras tanto es un botón de parada), tras 15 segundos sin hablar o a los 5 minutos. Salir del chat, enviar o cambiar de conversación termina el dictado, y el texto ya mostrado se queda en el cuadro de entrada
* `Función` Con 3-Macaw Speech instalado, la conversación por voz que se inicia con una pulsación larga en el micrófono tampoco abre ya la pantalla del reconocedor: lo que dices aparece en gris al final del cuadro de entrada, cada frase se envía al terminarla y la escucha se reanuda después de leer la respuesta; termina tras 8 segundos sin hablar, con el botón de salida de la barra de estado o al salir del chat, y tocar el micrófono mientras escucha envía enseguida lo que has dicho
* `Corrección` En una conversación seguida con un modelo local (sobre todo en la conversación por voz), el turno siguiente a veces se detenía con "Resource cache already has an active lease": pedía el modelo antes de que el turno anterior lo hubiera devuelto. Ahora el turno siguiente espera a que lo devuelva (normalmente menos de un segundo); si el modelo sigue realmente ocupado con otra tarea más de un minuto, se muestra "El modelo en el dispositivo sigue ocupado con otra tarea" en lugar del error interno
* `Corrección` En conversaciones largas con un modelo local, los mensajes más antiguos nunca se resumían (cada intento fallaba), por lo que el modelo olvidaba con más facilidad el principio de la conversación; ahora un modelo local resume después de 30 segundos de pausa en la conversación y cede el paso a un turno nuevo que empiece mientras tanto
* `Corrección` Con un modelo local y "Máximo de tokens de salida" en su valor predeterminado "Sin límite", cada turno solo incluía los dos turnos anteriores, por lo que el modelo pronto olvidaba lo dicho antes (por ejemplo, un nombre dado en el primer turno); un script de AutoJs6 que llamaba a `ai.session` con un modelo local y sin `maxTokens` fallaba en el primer turno. Ahora, con "Sin límite", se reserva una cuarta parte del contexto del modelo local (1024 tokens) para la respuesta y el resto para la conversación
* `Corrección` Después de chatear con un modelo local, un script de AutoJs6 que llamaba a un modelo local (o al revés) hacía que el chat y el servicio de scripts cargaran cada uno su propia copia del modelo, lo que duplicaba la memoria usada (unos 1,5 GB más con Gemma 4 E2B); en teléfonos con poca memoria el sistema podía terminar la llamada del script ("BINDER_DIED"). Ahora, antes de cargar el modelo, cada lado pide al otro que devuelva su copia sin usar, de modo que ambos tienen una solo mientras los dos generan una respuesta a la vez
* `Corrección` Cuando la apariencia del plugin no coincidía con la del sistema (por ejemplo, un sistema claro con el plugin siguiendo un AutoJs6 oscuro), un arranque en frío mostraba primero el modo y el idioma del sistema y luego saltaba a los del plugin. Ahora el plugin recuerda el último idioma, modo y color de tema de AutoJs6, así que la primera pantalla de un arranque en frío ya los usa; en Android 12 y posteriores además comunica su apariencia al sistema, así que desde el segundo inicio después de instalarlo la pantalla de inicio también la usa desde el principio (en Android 11 y anteriores la pantalla de inicio sigue al sistema)
* `Corrección` La conversación por voz y el dictado en directo en el cuadro de entrada mostraban "escuchando" antes de que el micrófono empezara a grabar de verdad, así que podían perderse las primeras palabras; ahora muestran primero "preparando el micrófono" y "escuchando" cuando empieza la grabación
* `Corrección` Al abrir el teclado con el chat al final, los mensajes más recientes quedaban tapados y el chat dejaba de seguir la respuesta en curso (en una conversación por voz con el teclado abierto ocurría en cada turno, y los mensajes solo se veían al cerrar el teclado). Ahora, cuando se abre el teclado o crece el cuadro de entrada, un chat que está al final sube con él y sigue la respuesta; si te has desplazado hacia arriba por el historial, o si "Seguir automáticamente la respuesta en curso" está desactivado, la posición no cambia
* `Mejora` Cuando otra aplicación está usando el micrófono (por ejemplo la escucha permanente de las versiones de 3-Stove Agent anteriores a la 1.5.0) o 3-Macaw Speech todavía no tiene un modelo de reconocimiento, ese dictado o ese turno de conversación abre en su lugar su ventana de reconocimiento (la ventana pausa la escucha de la otra aplicación y te guía para descargar un modelo); sin el permiso del micrófono se abre la pantalla de permisos de 3-Macaw Speech. Ajustes > Voz muestra si funciona el dictado en directo en el cuadro de entrada y, si no, por qué. Sin 3-Macaw Speech, o con "Preferir 3-Macaw Speech" desactivado, todo funciona como antes
* `Dependencia` Se añade la interfaz de plugin de voz speech-api de AutoJs6, contrato v3 (dictado en directo y conversación por voz en el cuadro de entrada)

# v1.8.0

###### 2026/11/27

* `Aviso` Después de añadir encabezados de solicitud a un servicio, la configuración de los servicios se guarda en un formato nuevo (también los archivos exportados que contienen encabezados de solicitud), que la versión 1.7.2 y anteriores no pueden leer. Para volver a una versión anterior, elimina primero los encabezados de solicitud de todos los servicios y guarda
* `Función` Los servicios en línea pueden tener encabezados de solicitud personalizados: en la página "Modelos y servicios", abre un servicio y toca "Encabezados de solicitud" en "Conexión" para añadirlos, editarlos o eliminarlos, hasta 16 por servicio. Hay tres orígenes de valor: un valor fijo; un valor secreto (marca "Secreto"; se marca de forma predeterminada cuando el nombre contiene auth, key, token o secret); y "Generado por conversación" (no cambia dentro de una conversación, ni siquiera al cambiar a otro modelo del mismo servicio). Pueden usarlos los servicios de los 6 proveedores. Los encabezados de solicitud se aplican automáticamente con la configuración del servicio, así que los scripts no necesitan cambios, y las sesiones persistentes de los scripts (ai.session) también usan un ID de sesión fijo
* `Función` Los valores secretos se guardan cifrados en este dispositivo; la interfaz solo muestra "Definido", no se vuelven a mostrar al editar y no se incluyen en las exportaciones. Tras importar o clonar un servicio, los valores secretos quedan "Sin definir" y la tarjeta del servicio indica "Falta un valor de encabezado"; el encabezado no se envía hasta que vuelvas a introducir el valor. Al cambiar de proveedor u origen HTTPS y guardar, los valores secretos guardados se borran junto con la clave API. Si en los detalles de error devueltos por el proveedor aparece una clave API o un valor secreto, se sustituye por [redacted]
* `Función` Los encabezados que envía el propio plugin (por ejemplo Authorization, x-api-key, Content-Type) y los que gestiona la conexión HTTP (por ejemplo Host, Content-Length) no se pueden personalizar, y el diálogo indica el motivo; User-Agent sí se puede personalizar (sustituye el valor predeterminado del plugin), y anthropic-beta se combina con el valor que el plugin calcula para la solicitud. Cuando el formato o la longitud de un nombre o un valor no son válidos, o el total de los encabezados de solicitud supera 8192 bytes, el diálogo también indica el motivo
* `Función` Al añadir un encabezado de solicitud puedes desplegar "Ajustes predefinidos comunes": elegir Sesión de OpenCode Go o Atribución de OpenRouter añade los encabezados correspondientes, y elegir Helicone o Cloudflare AI Gateway rellena el nombre, de modo que solo hay que introducir la clave. Cuando la dirección del servicio está en opencode.ai pero falta el encabezado de sesión x-opencode-session, la página de detalles del servicio muestra un aviso con un botón "Añadir"; si al probar la conexión o al chatear se recibe un error MissingSessionID, el mensaje de error explica la causa y ofrece un botón "Añadir encabezado de sesión" para resolverlo
* `Corrección` Cuando el idioma del plugin y el del sistema se escriben en sentidos opuestos (por ejemplo, el plugin cambiado a árabe en un sistema en chino), los botones de la parte inferior de los diálogos, como "Cancelar" y "Aceptar", ahora se invierten junto con el resto de la interfaz en lugar de quedarse en el lado del idioma del sistema

# v1.7.2

###### 2026/11/20

* `Mejora` La página del historial de versiones ahora se expande o contrae por versión: una versión contraída muestra su fecha y el número de entradas por categoría, una expandida nombra cada categoría una sola vez; todas las versiones se pueden expandir o contraer a la vez, la más reciente se abre expandida y el subtítulo muestra el nombre del plugin
* `Mejora` Se reescribieron las instrucciones del Centro de plugins en cinco partes: primeros pasos, funciones principales, uso en scripts, requisitos y preguntas frecuentes
* `Dependencia` Se añadió Jetpack Compose BOM 2026.09.00 (página Historial de versiones)
* `Dependencia` Se actualizaron AndroidX Core a 1.16.0, AndroidX Activity a 1.12.2 y AndroidX Lifecycle a 2.9.4 (los requiere Jetpack Compose)
* `Dependencia` Se actualizaron los plugins de compilación compartidos versión 1.9.0 -> 1.9.7

# v1.7.1

###### 2026/11/17

* `Mejora` Cuando se interrumpe la descarga de un modelo local recomendado (por ejemplo, si se corta la red), se reintenta automáticamente dos veces (tras unos 2 y 5 segundos), cada vez desde donde se detuvo; la descarga solo se muestra como fallida si ambos reintentos fallan. Tras actualizar desde la 1.7.0, una descarga de modelo sin terminar continúa desde la parte ya descargada en lugar de empezar de nuevo

# v1.7.0

###### 2026/11/14

* `Función` Ahora se pueden añadir adjuntos en el chat: toca "+" a la izquierda del cuadro de texto para elegir imágenes o archivos, hasta 20 por mensaje. Se admiten imágenes (hasta 5 MB cada una; las imágenes demasiado grandes se reducen automáticamente), archivos de texto UTF-8 (por ejemplo txt, md, json, csv y archivos de código, hasta 256 KB) y PDF (hasta 32 MB y 100 páginas). Las imágenes requieren que "Entrada de imágenes" esté activado para el modelo actual; por ahora los PDF solo se pueden enviar a servicios cuyo proveedor sea Anthropic o Gemini (con Gemini, los adjuntos de una solicitud no pueden superar 20 MB en total); los modelos locales aún no admiten adjuntos. Los adjuntos que el modelo actual no admite se muestran atenuados; quítalos o cambia de modelo antes de enviar
* `Función` Los adjuntos se guardan con el mensaje en los datos de la aplicación: el mensaje muestra miniaturas de las imágenes o los nombres de los archivos, y al tocar uno se abre en otra aplicación; los adjuntos elegidos pero aún no enviados se conservan al girar la pantalla o si se cierra la aplicación. Al continuar la conversación más adelante, los adjuntos anteriores se vuelven a enviar al modelo en la medida en que lo permita el contexto; de los que no caben, solo se indica al modelo el nombre del archivo. Los adjuntos de una conversación no pueden superar 48 MB en total; al eliminar una conversación se eliminan también sus adjuntos, y "Limpiar archivos sin referencia" en la página "Modelos y servicios" también elimina los adjuntos que ya no se usan
* `Función` Al regenerar una respuesta o editar y reenviar un mensaje ya no se elimina el resto de la conversación: en su lugar se crea una nueva versión de ese turno. Bajo la respuesta aparece "< 2/3 >", las flechas a ambos lados cambian de versión, los mensajes posteriores cambian con ella y, al volver a abrir la conversación, se muestra la última versión elegida. Cada turno tiene como máximo 8 versiones; cuando las versiones no mostradas de una conversación superan en total unos 2 MB, se descartan primero las más antiguas. La búsqueda, la exportación, la lectura en voz alta, el recuento de uso y la continuación de la conversación usan solo la versión mostrada, y al eliminar un mensaje con varias versiones solo se elimina la versión mostrada. Si vuelves a la 1.6.0 o anterior, solo se ve la versión mostrada en ese momento; en cuanto la versión anterior abre la página de chat, se descartan las demás versiones de todas las conversaciones, y volver a actualizar no las recupera
* `Función` Las conversaciones se pueden exportar como archivo Markdown o compartir como imagen: mantén pulsada una conversación en el panel lateral, o abre el menú de la página de chat, y elige "Exportar como Markdown" o "Compartir como imagen". Ambos contienen la versión mostrada; el archivo Markdown solo indica el nombre de los adjuntos, y la imagen muestra miniaturas de las imágenes o los nombres de los archivos; si la conversación tiene razonamiento, primero se pregunta si incluirlo (no se incluye de forma predeterminada). Tú eliges dónde guardar el archivo Markdown, y otros lectores de Markdown lo muestran correctamente; la imagen sigue el aspecto de la página de chat y después se abre el panel para compartir, y las conversaciones muy largas se reducen proporcionalmente (hasta 16384 píxeles de alto). Mientras una respuesta aún se está generando, espera a que termine para exportar
* `Corrección` En conversaciones largas, los mensajes más antiguos se resumen automáticamente para ahorrar contexto, pero algunos servicios en línea y modelos locales envolvían el resumen en marcas de bloque de código Markdown o le añadían texto explicativo, por lo que el resumen fallaba y el modelo olvidaba con más facilidad las partes anteriores de la conversación; ahora se quitan esas marcas y ese texto antes de leer el resumen
* `Corrección` Tras eliminar un modelo local, los archivos de caché creados al cargarlo por primera vez (hasta varios GB por modelo) seguían en la caché de la aplicación ocupando espacio; ahora, al eliminar un modelo local también se eliminan estas cachés. Las cachés que dejaron los modelos eliminados antes se limpian automáticamente la próxima vez que abras este plugin, o con "Limpiar archivos sin referencia" en la página "Modelos y servicios"; las cachés de los modelos locales que conservas no se ven afectadas
* `Mejora` Ajustes reorganizados: la página principal solo contiene los ajustes de apariencia y 5 entradas, "Conversación", "Modelos y servicios", "Voz", "Privacidad y permisos" y "Actualizaciones y acerca de", y cada ajuste aparece en un solo lugar; "Generación" dentro de "Conversación" pasa a llamarse "Longitud de salida y muestreo", su formulario ya no se cierra al deslizar hacia abajo ni al tocar fuera y pregunta antes si hay cambios sin guardar; el historial de versiones se movió a "Actualizaciones y acerca de". El menú y el panel lateral de la página de chat ya no tienen una entrada "Modelos" aparte, todo se abre desde "Ajustes"; al abrir los ajustes de este plugin desde AutoJs6 se va directamente a "Modelos y servicios", y Atrás vuelve a la página principal de ajustes
* `Mejora` Las antiguas páginas "Modelos" y "Servicios en línea" se unieron en una sola página "Modelos y servicios": arriba están el destino predeterminado y "Permitir redes móviles y de uso medido", y debajo dos secciones, "Servicios en línea" y "Modelos locales". Cada servicio y cada modelo local se muestra con el mismo tipo de tarjeta y una etiqueta "Predeterminado", "Listo", "Falta la API key" o "No disponible"; acciones como establecer como predeterminado, probar, renombrar, clonar, borrar la clave API y eliminar están en el menú a la derecha de cada tarjeta, e importar / exportar servicios, actualizar los modelos predefinidos y limpiar archivos sin referencia están en el menú a la derecha del título de cada sección. Toque un modelo local para ver sus detalles y copiar su ID. Los perfiles en línea pasan a llamarse "servicios" en todas partes
* `Mejora` El antiguo "Destino en línea predeterminado" y el modelo local seleccionado se unieron en un solo "Destino predeterminado", que puede ser cualquier modelo en línea o local y lo usan las conversaciones nuevas y los scripts que no indican un modelo; tras la actualización se conserva su elección predeterminada anterior. Si el destino predeterminado no está disponible por un tiempo (por ejemplo, tras borrar su clave API), se usa automáticamente otro modelo disponible hasta que vuelva a estarlo; si se elimina su servicio o su modelo, también se usa otro modelo disponible. El "Modelo predeterminado" de un servicio pasa a llamarse "Modelo preferido"
* `Mejora` Los servicios ahora se añaden y editan en una página de pantalla completa "Detalles del servicio" en lugar del antiguo formulario que aparecía desde abajo: arriba están los datos de conexión (nombre del servicio, proveedor, Base URL, clave API, etc.) y debajo la "Lista de modelos"; mantenga pulsada una fila o arrastre su controlador para cambiar el orden, o use el menú de cada fila para establecerlo como modelo preferido, marcarlo para "Entrada de imágenes", subirlo, bajarlo o quitarlo, y añada varios modelos a la vez. Por eso desaparecen los antiguos selectores "ID del modelo", "Modelo predeterminado" y "Modelos con entrada de imágenes". Toque la marca de verificación arriba a la derecha para guardar y después pruebe la conexión en la misma página; al volver con cambios sin guardar se pregunta antes, y lo que haya escrito se conserva al girar la pantalla o si el sistema recupera la aplicación en segundo plano. Tras cambiar el orden, el destino predeterminado y los favoritos siguen apuntando a los mismos modelos
* `Mejora` Descargar un modelo local recomendado ahora se hace en un solo paso: tras confirmar, el modelo se descarga en el almacenamiento privado de la aplicación y se importa automáticamente una vez verificado, sin tener que "Elegir ubicación" antes ni "Importar modelo descargado" después. Durante la descarga, la página "Modelos y servicios" muestra una tarjeta de descarga para pausar, reanudar o cancelar, y reintentar tras un error; si se corta la red o se cierra la aplicación, la parte descargada se conserva y al reanudar o reintentar se continúa desde donde se detuvo. La confirmación de descarga muestra la memoria mínima del modelo y avisa cuando el dispositivo tiene menos, aunque sigue permitiendo la descarga. Los archivos de modelo descargados antes en otra ubicación se pueden seguir añadiendo con "Importar archivo de modelo". Los modelos descargados se guardan en los datos de la aplicación y se eliminan al borrar esos datos o desinstalar la aplicación
* `Mejora` En el panel para cambiar de modelo, cada modelo aparece ahora una sola vez: los favoritos se muestran solo en el grupo "Favoritos" de arriba, ya no también bajo su servicio, y vuelven a su sitio al quitarlos de favoritos; los resultados de búsqueda ya no se agrupan y se muestran en una sola lista en el orden habitual. Cada fila muestra debajo su servicio, y los modelos locales muestran el tamaño del archivo; el grupo "En este dispositivo" pasa a llamarse "Modelos locales"

# v1.6.0

###### 2026/11/12

* `Función` Los perfiles en línea pueden fijar un esfuerzo predeterminado (Bajo, Medio, Alto, Muy alto o Máximo; con "Predeterminado" decide el modelo), y los perfiles de Anthropic pueden usar el modo rápido de forma predeterminada (respuestas más rápidas a un precio mayor); ambos también se pueden cambiar solo para la conversación actual, el cambio se guarda con la conversación y las conversaciones nuevas empiezan con los valores del perfil. Si un modelo no admite el nivel elegido, se usa el nivel inferior más cercano
* `Función` Cambiar de modelo ahora abre un panel desde abajo: búsqueda, modelos agrupados por perfil, favoritos fijados arriba y etiquetas que indican qué modelos admiten entrada de imágenes, razonamiento y modo rápido; el panel también cambia el esfuerzo y el modo rápido de la conversación actual, y "Administrar modelos y servicios" abajo abre los ajustes de modelos. La barra superior del chat muestra el esfuerzo y el modo rápido de la conversación actual
* `Función` El chat ahora muestra cómo piensa el modelo (Claude 5 y posteriores, Gemini 2.5 y posteriores, y los servicios compatibles con OpenAI que devuelven su razonamiento, como DeepSeek): mientras se genera la respuesta, el razonamiento aparece en tiempo real en una tarjeta encima de ella; al terminar, la tarjeta se contrae en "Pensó durante N s", y al tocarla se abre o se cierra. El razonamiento se guarda con la conversación, pero no se lee en voz alta ni aparece en la búsqueda de mensajes. Las opciones "Mostrar el razonamiento durante la generación" y "Contraer el razonamiento al terminar" están activadas de forma predeterminada y se pueden desactivar. Los scripts que llaman a la IA a través del plugin no reciben el razonamiento
* `Corrección` Una respuesta en generación se detenía al girar la pantalla o al cambiar el modo oscuro, el idioma o el tamaño de letra de los mensajes; ahora la respuesta sigue generándose, y una respuesta que termina mientras estás fuera del chat se muestra completa al volver
* `Corrección` Tras pulsar "Detener", la solicitud en línea seguía en segundo plano hasta completar la respuesta (y seguía contando en el uso); ahora pulsar Detener corta la solicitud en menos de 1 segundo, y lo mismo ocurre al crear una conversación, cambiar de conversación, cambiar de modelo o eliminar mensajes
* `Corrección` Los modelos Claude más recientes rechazaban las solicitudes de perfiles de Anthropic que fijaban temperatura, Top K o Top P; ahora los perfiles de Anthropic ya no envían estos tres ajustes, y la página de ajustes lo indica
* `Corrección` Tras cambiar el modelo predeterminado de un perfil, una conversación nueva ya abierta y sin mensajes seguía usando el modelo predeterminado anterior; ahora pasa al nuevo modelo predeterminado (salvo que hayas elegido otro modelo en esa conversación)
* `Corrección` Al añadir o editar un perfil en línea, deslizar hacia abajo sobre el formulario lo cerraba con facilidad y se perdía todo lo escrito; ahora el formulario solo se cierra con el botón de cerrar de arriba a la derecha, "Cancelar" o Atrás, pregunta antes de descartar los cambios sin guardar y conserva lo escrito al girar la pantalla
* `Corrección` Fallo de actualización automática del catálogo de modelos en línea tras el traslado de la documentación de Gemini y el cambio de formato de sus tablas

# v1.5.0

###### 2026/11/04

* `Función` Las aplicaciones con firma independiente solicitan acceso a IA en el complemento, ligado a su identidad e instalación; revocarlo en los ajustes detiene las solicitudes activas
* `Función` La pantalla permanece encendida mientras se genera una respuesta en lugar de apagarse al agotarse el tiempo de espera
* `Corrección` Las solicitudes AI siguientes fallaban si el servicio se detenía antes de cerrar la sesión anterior
* `Corrección` Las solicitudes AI consecutivas se rechazaban mientras se cerraba la sesión del modelo cancelada
* `Corrección` Los perfiles de Anthropic enviaban siempre max_tokens=1024 aunque el máximo de tokens de salida estuviera sin límite, por lo que las respuestas se cortaban hacia los 1024 tokens sin ningún aviso (los modelos Claude que razonan por defecto descuentan también su razonamiento); ahora el valor por defecto es 16384 tokens y una respuesta detenida en el límite de salida se marca bajo el mensaje como "Límite de salida alcanzado" (también en perfiles compatibles con OpenAI y Gemini)
* `Corrección` La prueba de conexión solo permitía al modelo 8 tokens de salida; los modelos Claude que razonan por defecto los gastaban en razonar sin devolver texto, así que un perfil de Anthropic bien configurado se daba por respuesta no válida. Ahora se permiten 1024 tokens
* `Corrección` Cuando fallaba la generación en la nube o la prueba de conexión solo se mostraba una categoría fija de fallo y la causa real (por ejemplo, un saldo de cuenta agotado) quedaba oculta; ahora bajo el mensaje de fallo aparecen el estado HTTP y la explicación del propio proveedor (máximo 300 caracteres, con las claves enmascaradas)

# v1.4.1

###### 2026/10/20

* `Corrección` Los APK de 1.4.0 solo declaraban las arquitecturas de procesador de 64 bits (arm64-v8a, x86_64), por lo que en teléfonos de 32 bits (armeabi-v7a, x86) el centro de plugins de AutoJs6 podía considerar el plugin incompatible; ahora se declaran correctamente las cuatro arquitecturas

# v1.4.0

###### 2026/10/20

* `Aviso` 3-Stone AI no pide el permiso del micrófono: graba la aplicación de reconocimiento. 3-Macaw Speech funciona totalmente sin conexión, otras aplicaciones de reconocimiento o de voz pueden usar la red, y el texto reconocido se envía al modelo seleccionado igual que el texto escrito
* `Función` Nuevo botón de micrófono dentro del cuadro de entrada: tócalo y habla, y el texto reconocido se inserta en el cursor para revisarlo antes de enviar. Con 3-Macaw Speech el reconocimiento es sin conexión; si no, se usa la aplicación de reconocimiento de voz del teléfono
* `Función` Las respuestas se pueden leer en voz alta: mantén pulsada una respuesta y elige "Leer en voz alta", o activa "Leer las respuestas en voz alta" en Ajustes > Voz para escuchar las respuestas nuevas mientras se generan. Las marcas de títulos y listas no se leen, y los bloques de código y las tablas se anuncian con una frase. Se prefieren las voces sin conexión de 3-Macaw Speech si está instalado
* `Función` Mantén pulsado el micrófono para una conversación por voz: lo que dices se envía enseguida y la aplicación vuelve a escuchar después de leer la respuesta. Una barra de estado sobre el cuadro de entrada muestra qué está pasando y permite salir en cualquier momento; mientras se lee una respuesta, tócala para interrumpir y hablar enseguida
* `Función` Pregunta a través del asistente digital de 3-Macaw Speech: mantén pulsado el botón de encendido, habla y toca "3-Stone AI" para recibir la respuesta en una conversación nueva, leída en voz alta. Otra pregunta de este tipo en menos de 10 segundos solo se pone en el cuadro de entrada, para evitar abusos
* `Función` Nuevo grupo "Voz" en Ajustes: lectura automática, "Preferir 3-Macaw Speech" y qué aplicación dicta y lee en este momento

# v1.3.0

###### 2026/10/15

* `Función` Unificar los ajustes con grupos planos, filas coherentes y diálogos redondeados centrados. El idioma, el modo nocturno, el color y el icono solo cambian al confirmar; Cancelar conserva los valores guardados. El color sigue AutoJs6 por defecto, con una paleta común, entrada HEX/RGB y vista previa local. Los fondos neutros se mantienen estables y los controles siguen el tema. El icono usa el modo adaptativo automático por defecto, conservando las elecciones explícitas al actualizar.
* `Corrección` A través de una pasarela compatible con OpenAI, los modelos Claude o Gemini transmiten una cadena vacía en lugar de "{}" como arguments de una herramienta sin parámetros; la sesión lo rechazaba como respuesta inválida y terminaba con ONLINE_INVALID_RESPONSE (así fallaron la primera ronda de herramientas de Claude Code Ex y una ronda de Gemini Ex de 3-Stove Agent en la pasarela AIGoCode). Ahora los arguments en blanco se tratan como un objeto vacío y el mensaje del asistente reenviado al modelo lleva la forma normalizada
* `Corrección` Las rondas de continuación de herramientas nativas restaban del límite de tokens de salida de la primera solicitud lo consumido en rondas anteriores, por lo que los turnos largos terminaban con ONLINE_INVALID_RESPONSE al agotarse el límite tras unas diez rondas (el caso de la calculadora de 3-Stove Agent fallaba entre la llamada 9 y la 14 tanto en Claude Code Ex como en Gemini Ex). Ahora cada continuación conserva el límite completo y el presupuesto de tarea del llamador acota el total, en línea con la decisión del 2026-09-29 de reiniciar el tiempo de espera de continuación
* `Corrección` El protocolo Gemini GenerateContent enviaba las declaraciones de herramientas y el responseSchema con su JSON Schema intacto, y la API oficial responde HTTP 400 ("Unknown name additionalProperties") ante palabras clave que no conoce, por lo que cada tarea de herramientas nativas de 3-Stove Agent fallaba en su primera llamada con ONLINE_REQUEST_REJECTED. Ahora solo se envía el subconjunto que Gemini admite (type, enum, properties, required, items, anyOf, minimum / maximum, minLength / maxLength, default y similares); los llamadores siguen validando argumentos y respuestas con el esquema completo
* `Corrección` Completar las traducciones de los ajustes de muestreo y proveedores de modelos en línea
* `Corrección` En la interfaz en árabe, 3-Stone AI, 4-bit y las revisiones de modelo que empiezan por un dígito ya no aparecen invertidas ni partidas (como Stone AI-3 y bit-4)
* `Mejora` Mantener el marco redondeado del icono de Acerca de con el interior transparente sobre el fondo de la página. Mostrar las opciones del lanzador desde arriba con notas más pequeñas.
* `Mejora` Tamaño visual uniforme de los iconos del lanzador y del Centro de complementos, con fondos transparentes y diseños en blanco, negro o grises neutros
* `Mejora` Los iconos del centro de plugins usan los tamaños, posiciones, imágenes claras y oscuras y fondos circulares ajustados en Icon Studio, conservando fuentes y parámetros reproducibles
* `Mejora` Los iconos de información de la aplicación de Android comparten las imágenes y los fondos claros y oscuros de Icon Studio, conservando las imágenes transparentes del centro de plugins y las opciones del lanzador

# v1.2.1

###### 2026/09/29

* `Aviso` Los cambios de compatibilidad de 32 bits son una versión candidata sin publicar. Consulta docs/dev/32-bit-compatibility-2026-09-29.md para las comprobaciones ejecutadas y los dispositivos pendientes.
* `Corrección` Cuando el host entrega una imagen de resultado de herramienta como descriptor de un archivo regular de su caché privada, reabrirlo mediante /proc/self/fd fallaba con EACCES porque el Provider no puede recorrer el directorio del host, y toda la continuación de herramientas se abortaba con PROTOCOL_VIOLATION; los archivos regulares ahora se leen mediante un descriptor duplicado (la lectura de un archivo regular nunca bloquea), mientras que las tuberías conservan la reapertura privada no bloqueante. En un dispositivo real (Sony XQ-DQ72, AutoJs6 5298, 3-Stove Agent 1.3.0), cada imagen de screen_capture enviada a los modelos Codex / Gemini como resultado de herramienta nativa sufría este fallo
* `Corrección` Tras cada lote aceptado de resultados de herramientas nativas, el tiempo límite de generación vuelve a empezar: antes todo el turno de herramientas, incluido el tiempo de espera de los resultados, compartía el tiempo límite de la primera solicitud, de modo que las tareas de varias rondas más largas siempre terminaban con TIMEOUT; ahora solo la espera sin enviar resultados sigue caducando con el tiempo límite original. Coherente con los cambios correspondientes del host AutoJs6 y de 3-Stove Agent
* `Corrección` Añadir APK x86 y armeabi-v7a para IA en línea e integración con el host; comprobar la ABI del proceso y las bibliotecas instaladas antes de habilitar la inferencia local, con un aviso en el gestor de modelos
* `Mejora` Unificar los iconos del lanzador de la serie Three con dibujos claros sobre un fondo oscuro fijo, mantener transparentes los del centro de complementos y de la aplicación según su tema y evitar fondos superpuestos en algunos dispositivos

# v1.2.0

###### 2026/09/26

* `Aviso` Versión de desarrollo no publicada. Las herramientas en línea usan AI Provider V2; su integración con Agent requiere el intermediario nativo del host build 5297+ y una versión compatible de Agent. El plugin devuelve llamadas al host y no ejecuta acciones del dispositivo por sí mismo.
* `Aviso` En Ajustes > IA en línea, edite un perfil y seleccione sus modelos con entrada de imágenes. Los perfiles existentes quedan desactivados por defecto. Las imágenes solo se envían a ese servicio. LiteRT y ai.session persistente siguen siendo de texto; las capturas de Agent requieren Android 11+, versiones compatibles de AutoJs6 y AI Agent, el grupo observe y la entrada de imágenes activada para el modelo exacto seleccionado.
* `Aviso` AiGoCode gpt-5.6-sol pasó las pruebas reales de imagen inicial e imagen en resultados de herramientas con Provider 1.2.0 / build 218. Estas pruebas con imágenes sintéticas no demuestran compatibilidad con otros destinos ni una tarea visual completa de Agent.
* `Función` Llamadas nativas a herramientas para destinos en línea compatibles con OpenAI, Anthropic Messages y Gemini GenerateContent, con argumentos en streaming, llamadas paralelas y continuación tras resultados
* `Función` Entrada JPEG/PNG y resultados de herramientas con imágenes mediante AI Provider 2.1 negociado, con ajustes por modelo
* `Función` Añadir actualización automática y manual de modelos predefinidos en línea con caché local y lista disponible sin conexión, conservando los perfiles guardados y los ID personalizados
* `Función` Agrupar los modelos predefinidos por proveedor y ampliar las opciones de OpenRouter con Qwen, Kimi, GLM, Grok, Meta y MiniMax, conservando los ID exactos
* `Corrección` Las lecturas de descriptores liberan hilos al cancelar o agotar el plazo y conservan los errores del productor de tuberías fiables
* `Corrección` Conservar categorías fijas de errores en línea en las devoluciones AI Provider, sin exponer solicitudes o respuestas ni añadir reintentos automáticos
* `Corrección` Corregir el fallo No APK found al ejecutar con F10 en IntelliJ IDEA usando el directorio APK real de AGP para cada variante y conservando las comprobaciones de alineación de 16 KB
* `Mejora` Actualizar los modelos en línea predefinidos según los catálogos oficiales, incluidos Claude Fable 5.1 y otros modelos actuales, y eliminar los identificadores retirados conservando los perfiles existentes y los modelos personalizados

# v1.1.4

###### 2026/09/19

* `Corrección` Advertencias de lectura de SDK XML v4 con AGP 9.1 y comprobaciones de alineación nativa de APK activadas por error al ensamblar pruebas unitarias JVM, mediante los plugins de compilación compartidos 1.8.3
* `Mejora` Tras compileSdk, targetSdk sube a 37 (Android 17); el comportamiento del plugin no depende del nuevo objetivo

# v1.1.3

###### 2026/09/15

* `Mejora` compileSdk sube a 37 (Android 17); targetSdk se mantiene en 36 hasta verificar el comportamiento que depende del objetivo

# v1.1.2

###### 2026/09/13

* `Corrección` Mantener la fecha de versión del complemento en inglés sin depender del idioma del equipo de compilación
* `Mejora` Recursos traducidos coherentes, activación explícita del complemento y validación de los paquetes de publicación

# v1.1.1

###### 2026/09/12

* `Función` Eliminar el modelo local seleccionado con selección automática de otro disponible y un aviso claro en las conversaciones que usan el modelo eliminado
* `Mejora` Marcar los modelos importados en el catálogo y ofrecer directamente la confirmación de descarga y la selección del destino
* `Mejora` Mejorar los resúmenes de ajustes que siguen AutoJs6, el contraste del tema y las acciones del historial de conversaciones
* `Mejora` Verificación de compilación de la alineación de páginas de 16 KB en bibliotecas nativas de 64 bits, con controles del contrato manifest e informes JSON

# v1.1.0

###### 2026/09/01

* `Función` Identidad de marca y de ejecución del plugin oficial de IA local de AutoJs6 consolidada como 3-Stone AI
* `Función` La integración entre procesos usa las identidades neutrales `ai-provider-api`, `org.autojs.plugin.ai.provider.api`, `org.autojs.plugin.AI_PROVIDER` e `IAiProvider`/`IAiSession`/`IAiCallback` sin conservar alias de las identidades reemplazadas
* `Función` Entrada de configuración de AI exportada, sin parámetros y protegida por permiso de firma para que AutoJs6 abra la configuración unificada del plugin sin enviar datos de perfiles ni credenciales
* `Función` Exposición directa de `local:*` y `profile:*` en el catálogo paginado de destinos de AI Provider V2, con provider/model/locality, estados configured y available, capacidades, límites, controles, orígenes HTTPS y una marca `isDefault` exacta independientes para cada destino
* `Función` Transferencia de `temperature`, `topK`, `topP` y `maxTokens` mediante solicitudes de generación AI Provider V2 a los controles de muestreo y tokens de salida de LiteRT-LM
* `Función` Informe de los recuentos exactos de tokens de entrada, salida y totales de LiteRT-LM, junto con la duración de generación medida por el proveedor, mediante `ai.chat().usage` y eventos usage de streaming
* `Función` Sesiones persistentes de AI Provider V2 y reutilización de Conversation de varios turnos con `ai.session` de AutoJs6 sin reenviar el historial anterior
* `Función` Decodificación nativa restringida por JSON Schema de LiteRT-LM mediante `structuredJson` y `responseSchema` de AutoJs6, compatible con llamadas únicas, streaming y sesiones persistentes, con validación estricta del JSON completo
* `Función` Perfiles backend explícitos `cpu`, `gpu` y `npu` como controles opcionales de destino de AI Provider V2, con informe de compatibilidad del dispositivo, aislamiento de caché por modelo/perfil y sin fallback desde perfiles no disponibles; GPU solo se declara tras una prueba de carga de OpenCL y NPU permanece no disponible porque su runtime EAP no está empaquetado
* `Función` Descarga directa de modelos LiteRT Community fijados a una ubicación SAF elegida, con progreso, cancelación precisa, limpieza, verificación de cabecera LiteRT-LM, tamaño y SHA-256, e importación directa posterior
* `Función` Se añadió un espacio de conversación iniciable con Markdown en streaming, historial persistente, aviso al sustituir una rama tras editar mensajes anteriores, búsqueda con varios resultados y entrada adaptada al teclado
* `Función` Se añadieron ajustes de aplicación para color del tema, modo oscuro, idioma, información de la aplicación y del desarrollador e historial de versiones, con Seguir AutoJs6 como valor predeterminado cuando sea posible
* `Función` Se añadieron ajustes de conversación para tamaño de fuente, comportamiento de Enter, output tokens ilimitados o personalizados y muestreo `temperature`, `topK` y `topP` predeterminado por el modelo o personalizado
* `Función` Se renderiza contenido `$\text{...}$` en línea durante el streaming, con comandos matemáticos comunes y estilos de superíndice y subíndice
* `Función` Se añadió un almacén de credenciales gestionado por el plugin con Android Keystore, AES-256-GCM, texto cifrado autenticado vinculado al profile, archivos privados atómicos entre procesos, consultas limitadas al estado configured y borrado inmediato del texto sin cifrar
* `Función` Se añadió un repositorio estricto y sin secretos de perfiles en línea para endpoints OpenAI Compatible solo por HTTPS, con UUID canónicos, metadatos atómicos entre procesos y reemplazo o eliminación obligatorios de la credencial al cambiar el provider o el origin
* `Función` Se añadió el backend interno del plugin para ejecución HTTPS OpenAI Compatible con perfiles de baseUrl, credencial y modelo personalizados, streaming SSE acotado y fallback JSON, cancelación precisa, usage del provider, historial persistente de turnos completados, mapping de JSON Schema y errores fijos sin datos sensibles; los destinos `profile:*` configurados lo invocan directamente mediante AI Provider V2
* `Función` Se añadieron preajustes de OpenAI, Anthropic, Gemini, DeepSeek y OpenRouter alineados con el catálogo del host; la capa unificada de ejecución en línea reutiliza el protocolo compatible con OpenAI y adapta por separado la autenticación, las solicitudes, los terminales SSE, el uso y JSON Schema nativos de Anthropic Messages y Gemini GenerateContent, sin fallback entre protocolos ni entre local y en línea
* `Función` Se añadió la UI de servicios en línea en 10 idiomas para añadir, editar y eliminar perfiles, sustituir y borrar claves API sin mostrarlas, elegir el destino predeterminado, exigir permiso para redes medidas antes de leer credenciales y ejecutar pruebas explícitas cancelables de hasta 120 segundos; los ajustes comparten el documento atómico entre procesos y actualizan dinámicamente el catálogo de destinos V2
* `Función` Se añadió un selector unificado de destinos locales y en la nube al chat del iniciador: cada conversación conserva una instantánea de destino, las conversaciones con mensajes recomiendan iniciar una nueva al cambiar y continuar con el contexto exige confirmación explícita y registra el cambio
* `Función` Se añadió a cada respuesta del asistente una instantánea del destino, proveedor, modelo y ubicación reales; la regeneración reutiliza exactamente el destino registrado, falla explícitamente si cambia o deja de estar disponible y nunca recurre silenciosamente al destino actual de la conversación
* `Función` Los fallos de generación local y en la nube permanecen en el destino seleccionado: el chat del iniciador añade una causa acotada sin datos sensibles, indica que no hubo fallback entre límites y ofrece un cambio manual explícito de destino sin descartar la salida parcial
* `Corrección` Se eliminaron los límites implícitos de 256 tokens y 4 KiB de los ejemplos ejecutables: omitir `maxTokens` usa ahora el valor predeterminado del modelo o motor y el ejemplo Binder directo usa los 64 KiB completos permitidos por el proveedor
* `Corrección` Se actualizó el ejemplo Binder de bajo nivel de las 10 instrucciones localizadas a las API finales de solicitud y lista de destinos de AI Provider V2
* `Corrección` Se corrigió que el gestor de modelos conservara los colores de texto del tema claro en el modo oscuro del sistema, lo que hacía ilegibles el texto, las casillas y las filas de modelos sobre el fondo oscuro
* `Corrección` Se mantuvo el editor visible sobre el teclado, se eligió el texto del botón Enviar según el contraste con el color del tema y se unificaron los controles de búsqueda anterior, siguiente y cerrar
* `Corrección` Se corrigió el bloqueo al cerrar una session desde un callback listener de generación, donde la espera de inactividad se esperaba a sí misma indefinidamente; el cierre sigue esperando los callbacks ya activos en otros hilos
* `Corrección` Se corrigió el rechazo del almacenamiento privado de perfiles en línea y credenciales cuando Android canonicaliza la raíz confiable `/data/user/0` como `/data/data`; se siguen rechazando los enlaces de hijos directos y las fugas de contención
* `Mejora` Descripción del plugin, instrucciones y README en 10 idiomas actualizados conforme a la formalización de la ruta unificada de destinos `ai.*`
* `Mejora` ROADMAP reescrito como hoja de ruta de funciones con elementos verificables individualmente
* `Mejora` Se normalizó la puntuación ASCII en la aplicación y en el texto localizado generado, con una prueba de regresión para el texto empaquetado y generado
* `Mejora` Se introdujo una capa compartida `AiBackend`/`AiTarget`/`AiBackendSession` para que el chat del iniciador y el proveedor Binder usen la misma ruta `LiteRtLocalBackend` de catálogo, capacidades, creación de sesiones, streaming y cancelación
* `Mejora` Se combinaron los targets locales `local:*` y en línea `profile:*` en un catálogo y despachador únicos a nivel de Application, se expusieron ambos directamente mediante AI Provider V2 y se derivaron dinámicamente provider locality, credential mode y HTTPS origins sin exponer bytes de credenciales
* `Mejora` Unificar el diseño del README y la gestión de versiones de la plataforma Gradle
* `Mejora` Abrir la página integrada del historial de versiones desde el botón correspondiente del diálogo de actualización

# v1.0.0

###### 2026/08/08

* `Función` Base de AI Provider en el dispositivo con ID y motor `three-stone-ai`, provider ID `autojs6.three-stone-ai` y variante `default`
* `Función` Generación de texto sin formato con LiteRT-LM y CPU, historial system, user y assistant y streaming controlado por credits
* `Función` Importación SAF de `.litertlm` al almacenamiento privado con límite de 8 GiB, reserva de espacio, SHA-256, fsync y activación atómica
* `Función` Una sesión activa, I/O limitada, cuotas de descriptores, cancelación, timeout, un estado terminal y verificación del llamador AutoJs6 con la misma firma
* `Función` Omisión explícita de las capacidades reasoning, tools, structured JSON, usage, red y credential
* `Función` APK arm64-v8a, x86_64 y universal con README, changelog, interfaz Android e instrucciones del plugin en 10 idiomas
* `Función` Pantalla de gestión de modelos para consultar el catálogo completo y el espacio usado en el almacenamiento privado, con selección atómica del modelo actual sin copiar archivos de modelo
* `Mejora` Conservación de generaciones anteriores con nombre de hash SHA-256 tras una importación de reemplazo para evitar carreras entre procesos con `:provider`, por lo que los archivos conservados siguen ocupando almacenamiento privado
* `Mejora` Se añadió un coordinador de importación única con alcance de aplicación y un pending journal sincronizado con fsync para mantener el trabajo al recrear Activity, recuperar en arranque frío, limpiar temporales stale y limitar el borrado a destinos creados por el intento actual y nunca publicados, mientras se conservan las generaciones publicadas, current e históricas con nombre de hash
* `Dependencia` Se añadió LiteRT-LM 0.15.0 para generación de texto con CPU en el dispositivo
