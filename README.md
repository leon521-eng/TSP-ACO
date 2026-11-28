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
| Ciudad de inicio | 0, fija en todos los casos |

## Estructura

```
aco-tsp/
  codigo-java/       Aco.java, DatasetLoader.java, Main.java, TwoOpt.java,
                     VerifySmall.java, VisorTSP.java
  datos/             wg59_xy.txt, uscap_xy.txt, sgb128_xy.txt (Burkardt)
  resultados-java/   CSV de convergencia y JSON de resultados (los genera Main)
```

Dependencias entre clases (un solo sentido, sin ciclos):
`Main → VerifySmall / Aco / TwoOpt → DatasetLoader`.

## Compilar y ejecutar

```bash
cd codigo-java
javac -d . *.java        # -d . es obligatorio: crea el paquete aco/

java aco.Main verify     # prueba de corrección: 6 ciudades vs fuerza bruta

# corrida suelta (archivo, iteraciones, semilla, prefijo de salida)
java aco.Main run ../datos/wg59_xy.txt 500 123 ../resultados-java/wg59

# protocolo oficial: 5 semillas a 300 iters, la mejor se re-corre a 500,
# y además pulido 2-opt
java aco.Main polish ../datos/wg59_xy.txt   ../resultados-java/wg59
java aco.Main polish ../datos/uscap_xy.txt  ../resultados-java/uscap
java aco.Main polish ../datos/sgb128_xy.txt ../resultados-java/sgb128
```

Salidas por dataset: `<prefijo>_convergencia.csv` (una fila por iteración,
mejor costo acumulado, monótono no creciente), `<prefijo>_resultado.json`
y, con `polish`, `<prefijo>_resultado_2opt.json` y
`<prefijo>_resultado_2opt_ruta.txt` (la ruta pulida, un índice por línea,
para que el visor la lea sin un parser JSON).

## Visor gráfico (Swing, sin dependencias)

```bash
cd codigo-java
java aco.VisorTSP        # correr polish antes para tener los ruta.txt
```

Selector de dataset arriba, ruta dibujada en azul, ciudades etiquetadas,
la ciudad 0 en rojo y la longitud total abajo — recalculada con
`tourLength` desde las coordenadas, no copiada del JSON. La ventana se
reescala sola al redimensionarla. Requiere un JRE con interfaz gráfica
(no el `headless`); si lanza `HeadlessException`, instala `jre-openjdk`.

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
  el óptimo o el NN no coinciden con la guía o si el ACO no supera al NN.
- `checkTour` — antes de escribir cada JSON, valida la ruta como
  permutación y recalcula su costo; si no coincide con el reportado en más
  de 1e-6, lanza excepción en vez de guardar un resultado falso.

## Referencias

- Dorigo, M. (1992). *Optimization, Learning and Natural Algorithms.* Tesis doctoral, Politecnico di Milano.
- Dorigo, Maniezzo, Colorni (1996). *Ant System.* IEEE Trans. SMC-B, 26(1), 29–41.
- Dorigo & Stützle (2004). *Ant Colony Optimization.* MIT Press.
- Burkardt, J. *CITIES — City Distance Datasets:* https://people.sc.fsu.edu/~jburkardt/datasets/cities/cities.html
