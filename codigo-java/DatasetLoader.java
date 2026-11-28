package aco;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Carga de datasets y utilidades de distancias.
 *
 * Espejo de load_xy / distance_matrix / tour_length de aco.py:
 * los archivos *_xy.txt de Burkardt tienen lineas de comentario que
 * empiezan con '#'; el resto son pares (x, y). Las distancias son
 * euclidianas a partir de las coordenadas.
 *
 * Es la unica clase que no depende de ninguna otra del proyecto: todas
 * las demas dependen de ella.
 */
public class DatasetLoader {

    /** Lee un archivo *_xy.txt y devuelve las coordenadas como double[n][2]. */
    public static double[][] loadXy(String path) throws IOException {
        List<double[]> rows = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\s+");
                rows.add(new double[]{
                        Double.parseDouble(parts[0]),
                        Double.parseDouble(parts[1])
                });
            }
        }
        return rows.toArray(new double[0][]);
    }

    /** Matriz de distancias euclidianas a partir de coordenadas (x, y). */
    public static double[][] distanceMatrix(double[][] coords) {
        int n = coords.length;
        double[][] dist = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double dx = coords[i][0] - coords[j][0];
                double dy = coords[i][1] - coords[j][1];
                dist[i][j] = Math.sqrt(dx * dx + dy * dy);
            }
        }
        return dist;
    }

    /**
     * Costo de una ruta: suma de aristas, incluida la de regreso al inicio.
     * El tour se representa sin repetir la ciudad de inicio al final:
     * [0, c1, ..., c_{n-1}]; el regreso a 0 es implicito.
     */
    public static double tourLength(int[] tour, double[][] dist) {
        int n = tour.length;
        double total = 0.0;
        for (int i = 0; i < n; i++) {
            total += dist[tour[i]][tour[(i + 1) % n]];
        }
        return total;
    }

    /**
     * Comprueba que `route` sea [0, ..., 0] con cada ciudad exactamente
     * una vez (longitud n+1, inicio/fin en 0, permutacion).
     */
    public static String validateRoute(int[] route, int n) {
        if (route.length != n + 1) {
            return "longitud " + route.length + " != " + (n + 1);
        }
        if (route[0] != 0 || route[n] != 0) {
            return "inicio/fin distinto de 0";
        }
        boolean[] seen = new boolean[n];
        for (int i = 0; i < n; i++) {
            int c = route[i];
            if (c < 0 || c >= n) {
                return "ciudad fuera de rango: " + c;
            }
            if (seen[c]) {
                return "ciudad repetida: " + c;
            }
            seen[c] = true;
        }
        return null; // valido
    }

    /** Formatea una ruta con regreso a 0 como "0 -> 1 -> ... -> 0". */
    public static String routeToString(int[] tour) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tour.length; i++) {
            if (i > 0) {
                sb.append(" -> ");
            }
            sb.append(tour[i]);
        }
        sb.append(" -> 0");
        return sb.toString();
    }
}
