# Android Auto · minigráficas «anillo + tendencia» y detalle por tema

Maquetas con datos de ejemplo (generadas con `gen.py`). Android Auto pinta él mismo listas,
botones y textos (siempre en oscuro); las gráficas son imágenes de la app y siguen el tema
elegido en el móvil.

| Tema | Minigráficas | Detalle |
|---|---|---|
| Aurora Glass | ![](minigraficas-aurora.png) | ![](detalle-aurora.png) |
| Neón Velocidad | ![](minigraficas-neon.png) | ![](detalle-neon.png) |
| Cockpit Carbono | ![](minigraficas-cockpit.png) | ![](detalle-cockpit.png) |
| Pista Minimal | ![](minigraficas-pista.png) | ![](detalle-pista.png) |
| Océano Fluido | ![](minigraficas-oceano.png) | ![](detalle-oceano.png) |

## Propuesta: gráfica de detalle al máximo

Android Auto no permite a las apps de la categoría IoT dibujar a pantalla completa (solo a
las de navegación); lo más grande es la imagen de la plantilla de detalle. La propuesta la
llena por completo con la gráfica, el valor actual en grande en una esquina y mín/máx en la otra.

![](detalle-propuesta.png)
