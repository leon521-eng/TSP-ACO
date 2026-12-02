# ACO en Java — TSP con Ant System y pulido 2-opt

Implementación desde cero de la Optimización por Colonia de Hormigas
(Ant Colony Optimization, Ant System de Dorigo) para resolver el Problema
del Viajero (TSP), en Java puro, sin librerías externas.

## Datos clave

| Elemento | Valor |
|---|---|
| Algoritmo | Ant System de Dorigo (1991/1992) + pulido 2-opt |
| Lenguaje | Java, JDK 8 o superior (probado con OpenJDK 27) |
| Dependencias | Ninguna. Solo `javac` y `java` |
| Datasets | WG59 (59 ciudades), USCAP (50), SGB128 (128) |
| Parámetros | α = 1, β = 5, ρ = 0.5, Q = 100, hormigas m = n |
| Ciudad de inicio | 0 por defecto; configurable con `--inicio=<k|random>` |

## Estructura

```
aco-tsp/
  codigo-java/       Aco.java, DatasetLoader.java, Main.java, TwoOpt.java,
                     VerifySmall.java, VisorTSP.java
  datos/             wg59_xy.txt, uscap_xy.txt, sgb128_xy.txt (Burkardt)
  resultados-java/   CSV, PNG, JSON, ruta.txt, reporte y log de cada corrida
                      (los genera Main)
```

Dependencias entre clases (un solo sentido, sin ciclos):
`Main → VerifySmall / Aco / TwoOpt / VisorTSP → DatasetLoader`.

## Compilar y ejecutar

```bash
cd codigo-java
javac -d . *.java        # -d . es obligatorio: crea el paquete aco/

java aco.Main verify     # prueba de corrección: 6 ciudades vs fuerza bruta

# corrida suelta (archivo, iteraciones, semilla, prefijo de salida)
java aco.Main run ../datos/wg59_xy.txt 500 123 ../resultados-java/wg59

# protocolo de 5 semillas a 300 iters, la mejor se re-corre a 500
java aco.Main protocol ../datos/wg59_xy.txt ../resultados-java/wg59

# protocolo oficial + pulido 2-opt (genera los resultados de la tabla)
java aco.Main polish ../datos/wg59_xy.txt   ../resultados-java/wg59
java aco.Main polish ../datos/uscap_xy.txt  ../resultados-java/uscap
java aco.Main polish ../datos/sgb128_xy.txt ../resultados-java/sgb128

# ciudad de partida de las hormigas (por defecto 0; "random" es reproducible)
java aco.Main polish ../datos/wg59_xy.txt ../resultados-java/wg59 --inicio=7
java aco.Main run ../datos/wg59_xy.txt 500 42 ../resultados-java/wg59 --inicio=random
```

Errores de datos o de argumentos salen en una línea y con código 1
(`Error: datos/x_xy.txt:7 valor no numerico`, `Error: ciudad de inicio
fuera de rango [0,58]: 999`), sin stack trace. `loadXy` valida que el
archivo exista, que cada fila tenga dos columnas numéricas, que haya al
menos 3 ciudades y que el `N` del encabezado (si el archivo lo declara)
coincida con las filas leídas.

Salidas por dataset en `resultados-java/`:

| Archivo | Contenido |
|---|---|
| `<p>_convergencia.csv` | `iteration,best_cost_so_far,iteration_best`; monótono no creciente |
| `<p>_convergencia.png` | gráfica de las dos columnas anteriores, con leyenda |
| `<p>_resultado.json` | resultado ACO con rutas, parámetros y nombres de los demás archivos |
| `<p>_resultado_ruta.txt` | ruta ACO, un índice por línea (la lee el visor) |
| `<p>_resultado_2opt.json` | resultado final con 2-opt; tiempos separados (`aco_…`, `two_opt_…`, `total_…`) y `convergence_csv` |
| `<p>_resultado_2opt_ruta.txt` | ruta pulida, un índice por línea |
| `<p>_ruta.png` | dibujo de la ruta final (la misma función que pinta el visor) |
| `<p>_reporte_tsp.txt` | reporte legible: datos, inicio, parámetros, semillas, resultados, validación y lista de archivos |
| `<p>_log.txt` | salida de consola de la corrida (`… 2>&1 \| tee`) |

## Visor gráfico (Swing, sin dependencias)

```bash
cd codigo-java
java aco.VisorTSP
```

Arriba: selector de dataset, selector de ciudad de inicio y el botón
**"Ejecutar ACO desde esa ciudad"**, que corre ACO + 2-opt en un
`SwingWorker` (sin bloquear la ventana) y pinta el resultado. Al centro,
la ruta: ciudades etiquetadas, la ciudad de partida en rojo y las aristas
en azul; abajo, la longitud total **recalculada** con `tourLength` desde
las coordenadas, no copiada del JSON.

Lee la ruta guardada más avanzada que encuentre
(`_resultado_2opt_ruta.txt`, y si no, `_resultado_ruta.txt`, que escribe
también `run`/`protocol`); si no hay ninguna, lo dice y ofrece ejecutar el
algoritmo. Al redimensionar la ventana todo se reescala solo. Ese mismo
dibujo es el que escribe `Main` en `<p>_ruta.png`, así que ventana y PNG
nunca difieren.

Requiere un JRE con interfaz gráfica (no el `headless`); si lanza
`HeadlessException`, instala `jre-openjdk`. Debe ejecutarse desde
`codigo-java/`, porque las rutas `../datos/` son relativas.

## Resultados obtenidos (protocolo de 5 semillas)

| Dataset | Ciudades | Vecino más cercano | ACO solo | ACO + 2-opt | Mejora 2-opt | Mejor semilla |
|---|---|---|---|---|---|---|
| WG59 | 59 | 1,360.974 | 1,098.961 | 1,058.696 | 3.66 % | 42 |
| USCAP | 50 | 22,004.463 | 20,241.441 | 19,222.140 | 5.04 % | 42 |
| SGB128 | 128 | 25,721.870 | 18,909.246 | 17,963.942 | 5.00 % | 1 |

La prueba de corrección (`java aco.Main verify`) reproduce el óptimo
exacto de 6 ciudades: 20.895 (fuerza bruta) vs 20.895 (ACO), gap 0.00 %,
con mejora del 27.0 % sobre el vecino más cercano (28.636).

## Pruebas automáticas

- `verify` — enumera las 120 rutas del ejemplo de 6 ciudades, calcula el
  vecino más cercano y corre el ACO con semilla 42; falla con código 1 si
  el óptimo o el NN no coinciden con la guía o si el ACO no supera al NN
  (comparación estricta: un empate también cuenta como fallo).
- `checkTour` — antes de escribir cada JSON, valida la ruta como
  permutación que cierra en su ciudad de inicio y recalcula su costo; si
  no coincide con el reportado en más de 1e-6, lanza excepción en vez de
  guardar un resultado falso.
- `loadXy` — rechaza archivos inexistentes, filas con una sola columna,
  valores no numéricos o no finitos, menos de 3 ciudades y un `N` de
  encabezado que no cuadre con las filas; cada mensaje dice archivo y línea.

## Referencias

- Dorigo, M. (1992). *Optimization, Learning and Natural Algorithms.* Tesis doctoral, Politecnico di Milano.
- Dorigo, Maniezzo, Colorni (1996). *Ant System.* IEEE Trans. SMC-B, 26(1), 29–41.
- Dorigo & Stützle (2004). *Ant Colony Optimization.* MIT Press.
- Burkardt, J. *CITIES — City Distance Datasets:* https://people.sc.fsu.edu/~jburkardt/datasets/cities/cities.html
