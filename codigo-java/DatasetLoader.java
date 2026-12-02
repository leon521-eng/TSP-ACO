package aco;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Carga de datasets y utilidades de distancias.
 *
 * Lee los archivos *_xy.txt (formato Burkardt: lineas de comentario que
 * empiezan con '#'; el resto son pares (x, y)). Las distancias son
 * euclidianas a partir de las coordenadas.
 *
 * Valida los datos al cargar: archivo inexistente, filas con menos de dos
 * columnas, valores no numericos, demasiadas pocas ciudades y discrepancia
 * con el N declarado en el encabezado (si el archivo lo trae). Cada error
 * dice en que archivo y linea fallo.
 *
 * Es la unica clase que no depende de ninguna otra del proyecto: todas
 * las demas dependen de ella.
 */
public class DatasetLoader {

    /** "Number of points N is    128" en el encabezado de sgb128_xy.txt. */
    private static final Pattern DECLARED_N =
            Pattern.compile("Number of points N is\\s+(\\d+)");

    /**
     * Lee un archivo *_xy.txt y devuelve las coordenadas como double[n][2].
     * Lanza IOException con un mensaje claro si faltan registros o el
     * archivo esta mal formado.
     */
    public static double[][] loadXy(String path) throws IOException {
        File f = new File(path);
        if (!f.isFile()) {
            throw new IOException("no existe el archivo: " + path);
        }
        List<double[]> rows = new ArrayList<>();
        int declared = -1;
        int lineNo = 0;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                lineNo++;
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.startsWith("#")) {
                    Matcher m = DECLARED_N.matcher(line);
                    if (m.find()) {
                        declared = Integer.parseInt(m.group(1));
                    }
                    continue;
                }
                String[] parts = line.split("\\s+");
                if (parts.length < 2) {
                    throw new IOException(path + ":" + lineNo
                            + " se esperaban 2 columnas (x y), hay " + parts.length);
                }
                double x;
                double y;
                try {
                    x = Double.parseDouble(parts[0]);
                    y = Double.parseDouble(parts[1]);
                } catch (NumberFormatException e) {
                    throw new IOException(path + ":" + lineNo
                            + " valor no numerico: " + line);
                }
                if (!Double.isFinite(x) || !Double.isFinite(y)) {
                    throw new IOException(path + ":" + lineNo
                            + " coordenada no finita: " + line);
                }
                rows.add(new double[]{x, y});
            }
        }
        if (rows.size() < 3) {
            throw new IOException("muy pocas ciudades (" + rows.size()
                    + ") en " + path);
        }
        if (declared != -1 && declared != rows.size()) {
            throw new IOException("faltan registros: el encabezado de " + path
                    + " declara " + declared + " ciudades y hay " + rows.size());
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
     * [start, c1, ..., c_{n-1}]; el regreso a start es implicito.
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
     * Comprueba que `route` sea [k, ..., k] con cada ciudad exactamente
     * una vez (longitud n+1, primer y ultimo elemento iguales, permutacion).
     * La ciudad de inicio es la propia ruta, no un 0 fijo.
     */
    public static String validateRoute(int[] route, int n) {
        if (route.length != n + 1) {
            return "longitud " + route.length + " != " + (n + 1);
        }
        if (route[0] != route[n]) {
            return "no cierra en la ciudad de inicio: " + route[0] + " != " + route[n];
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

    /** Formatea una ruta con su cierre: "0 -> 1 -> ... -> 0". */
    public static String routeToString(int[] tour) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tour.length; i++) {
            if (i > 0) {
                sb.append(" -> ");
            }
            sb.append(tour[i]);
        }
        sb.append(" -> ").append(tour.length > 0 ? tour[0] : 0);
        return sb.toString();
    }
}
