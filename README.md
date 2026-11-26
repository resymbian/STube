# STube

Cliente J2ME de [S60Tube](https://s60tube.io.vn/) para el **Nokia E51** y otros
Symbian S60 de 240×320. Busca vídeos y música, reproduce el vídeo con el
RealPlayer nativo (streaming y aceleración por hardware) y ofrece un reproductor
de audio integrado que sigue sonando al minimizar la aplicación.

<p align="center">
  <img src="res/logo160.png" width="128" alt="STube">
</p>

## Qué hace

- Búsqueda de YouTube a través de S60Tube, con carátulas, canal, duración y
  paginación de resultados.
- Al abrir un resultado aparece un menú de salida:
  - **Música** — reproductor MIDP integrado (MP3 de S60Tube).
  - **Vídeo MP4** — `MIDlet.platformRequest()` a RealPlayer, sin cargar el vídeo
    en el heap de Java.
  - **Vídeo 3GP** — si S60Tube devuelve un enlace 3GP para ese vídeo.
  - **RTSP directo** — si la ficha incluye un `rtsp://`.
- Reproductor de música a pantalla completa con carátula, estado, tiempo
  transcurrido, barra de progreso y controles por softkeys/cruceta.
- Lista de reproducción automática: al terminar una canción pasa a la siguiente
  y permite anterior/siguiente, pausa, detener y volumen.
- Interfaz propia dibujada sobre `Canvas`: splash con logo, spinners y barras de
  carga, tarjetas, carátulas con caché en memoria y barra de "sonando ahora".
- Ajustes persistentes en RMS: servidor, volumen y preferencia 3GP/MP4.
- Interfaz en inglés, deliberadamente compacta: una búsqueda, una lista y un
  menú de acciones; sin tarjetas ni textos secundarios.
- Estructura por capas preparada para añadir descargas, favoritos, historial,
  ecualizador, etc.

## Compilar

Requisitos:

- JDK 8 (para `-source 1.3` y ProGuard).
- Los JAR de CLDC 1.1 / MIDP 2.0 de MicroEmulator (solo compilación) y
  ProGuard. Por defecto el script los busca en `../resygram/sdk`, que es el
  toolchain ya presente en este workspace.
- Opcional: `MIDP_CP=/ruta/cldc.jar:/ruta/midp.jar` y
  `PROGUARD_JAR=/ruta/proguard.jar`.

```sh
cd stube
./tools/build.sh
# o con nombre versionado:
./tools/build.sh -ArtifactName STube-1.0.0
```

Salida:

```
dist/STube-1.0.0.jar
dist/STube-1.0.0.jad
```

Las clases se compilan contra CLDC/MIDP, se preverifican con
`ProGuard -microedition` y el JAR se empaqueta con `res/icon.png` (48×48) y el
logo. El `MIDlet-Jar-Size` del JAD se calcula del JAR real; no renombres los
archivos después.

La app usa `javax.microedition.media` (JSR-135/MMAPI), disponible en el E51.
`README` y el build asumen MIDP 2.0 + CLDC 1.1.

## Instalar en el E51

1. Copia el `.jar` y el `.jad` con el mismo nombre base a una carpeta del
   teléfono (USB, Bluetooth o tarjeta de memoria).
2. Abre el `.jad` desde el administrador de archivos. Si el teléfono lo rechaza,
   abre el `.jar`.
3. Acepta el acceso a la red cuando lo pregunte.
4. Para vídeo, el RealPlayer nativo debe estar instalado (viene con S60).

El icono de la aplicación es `res/icon.png`. No hace falta firmar el MIDlet;
S60 mostrará los avisos habituales de una app sin firmar.

## Controles

| Pantalla | Softkey izq. | Softkey der. | Cruceta |
|---|---|---|---|
| Inicio | Opciones (Ajustes, Acerca, Abrir enlace, Salir) | Buscar | mover foco; OK busca |
| Resultados | Opciones (+ Atrás) | Abrir | arriba/abajo; al final carga más |
| Menú de vídeo | Opciones (+ Atrás) | Reproducir | elegir salida |
| Reproductor | Opciones (+ Atrás) | Play/Pausa/Reintentar | izq./der. canción; arriba/abajo volumen |

El menú de opciones siempre incluye **Atrás**, porque en pantalla completa el
E51 entrega las softkeys al Canvas. La tecla de borrado (`-8`) también actúa
como atrás cuando el terminal la envía.

## Cómo habla con S60Tube

El servicio es HTML WAP, no JSON. Todo el parseo vive en
`stube/net/S60TubeApi.java`:

| Uso | Endpoint |
|---|---|
| Buscar | `GET /search?q=<consulta>` |
| Siguiente página | el propio enlace `action=next` de la página |
| Ficha de vídeo | `GET /video/<id>` |
| Stream MP4 | `GET /videoplayback?v=<id>` |
| Estado del audio | `GET /audio/<id>` |
| Stream MP3 | `GET /audioplayback?v=<id>` |
| Carátula | `http://img.youtube.com/vi/<id>/default.jpg` |
| Carátula grande | `http://img.youtube.com/vi/<id>/mqdefault.jpg` |

Notas de compatibilidad:

- Las carátulas se piden por **HTTP**, porque la pila TLS del E51 no negocia los
  certificados modernos de YouTube. Si fallan, se dibuja una portada
  generada con el título.
- Antes de abrir el vídeo se consulta `/video/<id>`; eso también sirve de
  "warm-up" para el endpoint de streaming.
- En el momento de escribir esto S60Tube publica MP4 360p y MP3 128 kbps. Los
  enlaces 3GP y RTSP no están disponibles para todos los vídeos; el menú los
  muestra deshabilitados cuando la ficha no los trae. **Abrir enlace…** en el
  menú de Inicio/Ajustes permite lanzar un RTSP manualmente.
- El audio de algunos vídeos aparece como "processing" en S60Tube. El
  reproductor muestra el progreso, reintenta durante unos segundos y ofrece
  **Reintentar** y **Abrir audio en RealPlayer**.
- El servidor se puede cambiar en Ajustes (por ejemplo un espejo o HTTPS).
  **Abrir enlace…** vive ahora en el menú de Inicio.
- En algunas firmwares S60, una cabecera HTTP extra o el primer intento de
  conexión (punto de acceso despertando) produce un `IOException` numérico
  como `136`. La petición usa solo `User-Agent`, reintenta una vez y la
  pantalla de error muestra instrucciones en lugar del código. Si persiste,
  revisa en el teléfono el punto de acceso de la aplicación y que el acceso a
  red esté permitido.

## Estructura

```
src/stube/
  app/StubeMidlet.java     ciclo de vida, navegación, playlist y resolución de audio
  media/AudioEngine.java   Player MIDP, play/pausa/stop, close+deallocate, listener EOM
  model/                   Video, VideoLinks, AudioState, SearchPage
  net/Http.java            GET con redirecciones y límite de bytes
  net/S60TubeApi.java      endpoints + parser HTML
  net/ThumbnailLoader.java descarga/caché LRU de carátulas y portada
  store/                   Settings y búsquedas recientes en RMS
  ui/                      Canvas a pantalla completa, pantallas y chrome dibujado
  util/                    texto, entidades HTML e imágenes (escalado por caja)
res/
  icon.png                 icono 48×48
  logo.png / logo160.png   marca para splash y Acerca de
test/stubetest/Render.java arnés de escritorio (MicroEmulator) para capturas
```

Ideas de extensión que la separación actual deja baratas: una pantalla de
descargas usando `FileConnection`, favoritos en RMS, historial de reproducción,
un tema claro, o un proveedor alternativo implementando la misma interfaz que
`S60TubeApi`.

## Créditos y aviso

Contenido y streaming: [S60Tube](https://s60tube.io.vn/). Reproductor de vídeo:
RealPlayer de Symbian. El cliente es un proyecto independiente y no está
afiliado a YouTube, Nokia ni S60Tube. El logo se generó para este proyecto y
vive en `res/`.
