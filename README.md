# Velas Study (v0.1)

App Android nativa (Kotlin + Jetpack Compose + Room + Retrofit + Gemini).

## Obtener la APK
**Opción A – sin PC (desde el móvil):** sube esta carpeta a un repositorio de GitHub. La acción
`.github/workflows/build.yml` compila sola y deja `VelasStudy-debug-apk` en la pestaña *Actions → Artifacts*.

**Opción B – Android Studio:** abre la carpeta, espera el sync y pulsa *Build > Build APK*.
(O en terminal con Gradle 8.7 instalado: `gradle assembleDebug`.)

## Primer uso
Ajustes → pega tu clave de Gemini (https://aistudio.google.com/apikey). La clave se guarda cifrada en el teléfono.
Opcional: clave de YouTube Data API para la búsqueda de vídeos.

## Qué funciona (código real, sin comprobar en dispositivo)
Tutor IA con 8 modos e historial · Biblioteca PDF (importar, buscar, favoritos, compartir) · Visor PDF con posición guardada
· Análisis IA del PDF (resumen, glosario, cuestionario, fichas, preguntas con páginas) · Cuadernos con tinta, borrador,
3 tipos de hoja, autoguardado, revisión de procedimientos con IA y transcripción · Calculadora científica + resolutor
paso a paso (texto o foto) · Fichas con repetición espaciada · Planificador con plan IA · Mapas conceptuales (outline + IA)
· Investigación (OpenAlex) y vídeos (YouTube) · Progreso real · Ajustes.

## Pendiente (honesto)
Exámenes completos con calificación · anotaciones/resaltado en PDF · mapa con lienzo y exportación PNG/PDF · Crossref ·
IA local (llama.cpp) · sincronización en la nube · notificaciones (WorkManager) · copia de seguridad · modo claro/oscuro manual.
