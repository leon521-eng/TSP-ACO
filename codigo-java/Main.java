package aco;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Corredor del ACO en Java: protocolo de 5 semillas, pulido 2-opt y
 * escritura de todas las salidas (CSV, JSON, ruta.txt, PNGs y reporte).
 *
 * Main NO contiene nada del algoritmo: lee argumentos, llama a las demas
 * clases, valida la ruta y escribe los archivos de salida.
 *
 * Uso (desde codigo-java/, despues de compilar con `javac -d . *.java`):
 *
 *   java aco.Main verify
 *       Ejemplo de 6 ciudades: fuerza bruta, vecino mas cercano y ACO.
 *
 *   java aco.Main run <archivo_xy> <iteraciones> <semilla> <prefijo_salida>
 *       Una corrida ACO con la semilla indicada (seed_selection =
 *       "semilla manual").
 *
 *   java aco.Main protocol <archivo_xy> <prefijo_salida>
 *       Semillas [1, 7, 42, 123, 2026] a 300 iteraciones, se queda con la
 *       mejor y la re-corre a 500 iteraciones (seed_selection = "mejor de
 *       5 semillas").
 *
 *   java aco.Main polish <archivo_xy> <prefijo_salida>
 *       Igual que protocol y ademas aplica 2-opt al mejor tour.
 *
 * Opcion opcional en run/protocol/polish:
 *
 *   --inicio=<k|random>   ciudad de partida de todas las hormigas
 *                         (k en [0, n-1]; "random" elige una con la semilla
 *                         SEED_RANDOM_INICIO, asi sigue siendo reproducible).
 *                         Por defecto: 0.
 *
 * Salidas (en la carpeta del prefijo):
 *   <p>_convergencia.csv    una fila por iteracion
 *   <p>_convergencia.png    grafica de la convergencia
 *   <p>_resultado.json      resultado ACO
 *   <p>_resultado_ruta.txt  ruta ACO, un indice por linea
 *   <p>_ruta.png            dibujo de la ruta final
 *   <p>_resultado_2opt.json / <p>_resultado_2opt_ruta.txt  (solo polish)
 *   <p>_reporte_tsp.txt     reporte legible con todo lo anterior
 *
 * Ejemplo completo:
 *   java aco.Main polish ../datos/wg59_xy.txt ../resultados-java/wg59
 */
public class Main {

    static final long[] SEEDS_TRIED = {1, 7, 42, 123, 2026};
    static final String SEL_PROTOCOL = "mejor de 5 semillas";
    static final String SEL_MANUAL = "semilla manual";

    /** Semilla con la que se resuelve un inicio "random", para reproducirlo. */
    static final long SEED_RANDOM_INICIO = 2026L;

    static final int ANCHO_PNG = 900;
    static final int ALTO_PNG = 700;

    public static void main(String[] args) {
        // Punto decimal en cualquier sistema (CSV y mensajes con "1098.961").
        Locale.setDefault(Locale.US);
        try {
            dispatch(args);
        } catch (Exception ex) {
            // Un error de datos o de argumentos se informa en una linea,
            // sin stack trace. Ej.: "Error: datos/x_xy.txt:7 valor no numerico".
            System.err.println("Error: " + ex.getMessage());
            System.exit(1);
        }
    }

    private static void dispatch(String[] args) throws IOException {
        // Separa la opcion --inicio=<k|random> de los argumentos posicionales.
        String inicioArg = null;
        List<String> posicionales = new ArrayList<>();
        for (String a : args) {
            if (a.startsWith("--inicio=")) {
                inicioArg = a.substring("--inicio=".length());
            } else {
                posicionales.add(a);
            }
        }
        String[] p = posicionales.toArray(new String[0]);
        if (p.length == 0) {
            usage();
            return;
        }
        switch (p[0]) {
            case "verify":
                VerifySmall.main(new String[0]);
                break;
            case "run": {
                require(p, 5,
                        "run <archivo_xy> <iteraciones> <semilla> <prefijo_salida> [--inicio=<k|random>]");
                String xy = p[1];
                int iters = Integer.parseInt(p[2]);
                long seed = Long.parseLong(p[3]);
                int start = resolveStart(inicioArg, xy, seed);
                runSingle(xy, iters, seed, p[4], new long[]{seed}, SEL_MANUAL, start);
                break;
            }
            case "protocol": {
                require(p, 3, "protocol <archivo_xy> <prefijo_salida> [--inicio=<k|random>]");
                runProtocol(p[1], p[2], false, inicioArg);
                break;
            }
            case "polish": {
                require(p, 3, "polish <archivo_xy> <prefijo_salida> [--inicio=<k|random>]");
                runProtocol(p[1], p[2], true, inicioArg);
                break;
            }
            default:
                usage();
                break;
        }
    }

    private static void usage() {
        System.out.println("Uso:");
        System.out.println("  java aco.Main verify");
        System.out.println("  java aco.Main run <archivo_xy> <iteraciones> <semilla> <prefijo_salida> [--inicio=<k|random>]");
        System.out.println("  java aco.Main protocol <archivo_xy> <prefijo_salida> [--inicio=<k|random>]");
        System.out.println("  java aco.Main polish <archivo_xy> <prefijo_salida> [--inicio=<k|random>]");
    }

    private static void require(String[] args, int n, String usage) {
        if (args.length < n) {
            System.out.println("Uso: java aco.Main " + usage);
            System.exit(1);
        }
    }

    /**
     * Convierte la opcion --inicio en una ciudad valida para un dataset de
     * n ciudades. "random" usa una semilla fija para que la eleccion sea
     * repetible; un entero fuera de [0, n-1] es un error.
     */
    static int parseStart(String s, int n, long seed) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        if (s.equalsIgnoreCase("random")) {
            int k = new java.util.Random(seed).nextInt(n);
            System.out.printf("  inicio random (semilla %d): ciudad %d%n", seed, k);
            return k;
        }
        int k;
        try {
            k = Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "--inicio debe ser un entero en [0," + (n - 1) + "] o \"random\", no: " + s);
        }
        if (k < 0 || k >= n) {
            throw new IllegalArgumentException(
                    "ciudad de inicio fuera de rango [0," + (n - 1) + "]: " + k);
        }
        return k;
    }

    /** Carga el dataset solo para saber n y resolver la ciudad de inicio. */
    static int resolveStart(String inicioArg, String xyPath, long seed) throws IOException {
        return parseStart(inicioArg, DatasetLoader.loadXy(xyPath).length, seed);
    }

    /**
     * Una corrida ACO: carga, vecino mas cercano, ACO, validacion de la
     * ruta y escritura de CSV + JSON + ruta.txt + PNGs + reporte.
     * `seedsTried` y `seedSelection` solo describen en el JSON como se
     * eligio la semilla. `start` ya viene resuelto por quien llama.
     */
    static Aco.Result runSingle(String xyPath, int iters, long seed, String outPrefix,
                                long[] seedsTried, String seedSelection, int start)
            throws IOException {
        double[][] coords = DatasetLoader.loadXy(xyPath);
        int n = coords.length;
        String dataset = datasetName(xyPath);
        System.out.printf("[%s] %d ciudades, %d iteraciones, semilla %d, inicio %d%n",
                dataset, n, iters, seed, start);
        double[][] dist = DatasetLoader.distanceMatrix(coords);

        Aco.NnResult nn = Aco.nearestNeighbour(dist, start);
        System.out.printf("[%s] vecino mas cercano desde %d: %.3f%n",
                dataset, start, nn.cost);

        Aco.Result res = Aco.run(dist, iters, Aco.ALPHA, Aco.BETA, Aco.RHO, Aco.Q,
                seed, start, true);
        System.out.printf("[%s] ACO: mejor costo %.3f en %.1f s  (mejora vs NN: %.1f%%)%n",
                dataset, res.bestCost, res.timeSeconds,
                100.0 * (nn.cost - res.bestCost) / nn.cost);

        // Control de integridad: nunca se guarda una ruta invalida.
        checkTour(res.bestTour, res.bestCost, dist, "ACO", start);

        writeConvergenceCsv(outPrefix + "_convergencia.csv", res.convergence,
                res.iterationBest);
        writeConvergencePng(outPrefix + "_convergencia.png", res.convergence,
                res.iterationBest, dataset);
        writeResultJson(outPrefix + "_resultado.json", dataset, n, res, nn.cost,
                seedsTried, seedSelection, baseName(outPrefix));
        writeRouteTxt(outPrefix + "_resultado_ruta.txt", res.bestTour, start);
        writeRutaPng(outPrefix + "_ruta.png", coords, res.bestTour, start);
        writeReporte(outPrefix + "_reporte_tsp.txt", xyPath, dataset, n, start,
                nn.cost, res, null, seedsTried, seedSelection);
        System.out.printf("[%s] guardado: %s_convergencia.csv/.png, %s_resultado.json, "
                        + "%s_resultado_ruta.txt, %s_ruta.png, %s_reporte_tsp.txt%n",
                dataset, outPrefix, outPrefix, outPrefix, outPrefix, outPrefix);
        return res;
    }

    /**
     * Protocolo de 5 semillas a 300 iteraciones; la mejor se re-corre a 500.
     * Si polish=true, ademas aplica 2-opt al mejor tour y repite el reporte
     * con la seccion final.
     *
     * Como java.util.Random con la misma semilla es determinista, las
     * primeras 300 iteraciones de la re-corrida repiten las de la prueba,
     * asi que el resultado a 500 nunca es peor que el de 300.
     */
    static void runProtocol(String xyPath, String outPrefix, boolean polish,
                            String inicioArg) throws IOException {
        double[][] coords = DatasetLoader.loadXy(xyPath);
        int n = coords.length;
        String dataset = datasetName(xyPath);
        // Una sola ciudad de inicio para toda la prueba y la re-corrida.
        int start = parseStart(inicioArg, n, SEED_RANDOM_INICIO);
        double[][] dist = DatasetLoader.distanceMatrix(coords);
        double nnCost = Aco.nearestNeighbour(dist, start).cost;
        System.out.printf("[%s] %d ciudades — protocolo 5 semillas a 300 iters "
                + "(inicio %d, NN: %.3f)%n", dataset, n, start, nnCost);

        long bestSeed = SEEDS_TRIED[0];
        double bestCost = Double.POSITIVE_INFINITY;
        for (long seed : SEEDS_TRIED) {
            Aco.Result r = Aco.run(dist, 300, Aco.ALPHA, Aco.BETA, Aco.RHO, Aco.Q,
                    seed, start, false);
            System.out.printf("[%s] semilla %d: %.3f (%.1f s)%n",
                    dataset, seed, r.bestCost, r.timeSeconds);
            if (r.bestCost < bestCost) {
                bestCost = r.bestCost;
                bestSeed = seed;
            }
        }
        System.out.printf("[%s] mejor semilla: %d (%.3f) -> re-corrida a 500 iters%n",
                dataset, bestSeed, bestCost);

        Aco.Result res = runSingle(xyPath, 500, bestSeed, outPrefix,
                SEEDS_TRIED, SEL_PROTOCOL, start);

        if (polish) {
            TwoOpt.Result opt = TwoOpt.polish(res.bestTour, dist);
            checkTour(opt.tour, opt.cost, dist, "2-opt", start);
            double improvement = 100.0 * (res.bestCost - opt.cost) / res.bestCost;
            writeTwoOptJson(outPrefix + "_resultado_2opt.json", dataset, n, res,
                    opt, improvement, baseName(outPrefix));
            writeRouteTxt(outPrefix + "_resultado_2opt_ruta.txt", opt.tour, start);
            // La ruta final del proyecto es la pulida: el PNG la pinta.
            writeRutaPng(outPrefix + "_ruta.png", coords, opt.tour, start);
            writeReporte(outPrefix + "_reporte_tsp.txt", xyPath, dataset, n, start,
                    nnCost, res, opt, SEEDS_TRIED, SEL_PROTOCOL);
            System.out.printf("[%s] ACO %.3f -> 2-opt %.3f (mejora %.2f%%, %d swaps, %.2f s)%n",
                    dataset, res.bestCost, opt.cost, improvement,
                    opt.swaps, opt.timeSeconds);
        }
    }

    /**
     * Valida una ruta antes de guardarla: debe cerrar en su propia ciudad
     * de inicio y ser una permutacion valida (validateRoute); su costo,
     * recalculado desde cero, debe coincidir con el que reporta el
     * algoritmo. Si no, lanza excepcion.
     */
    static void checkTour(int[] tour, double reportedCost, double[][] dist,
                          String who, int start) {
        int n = tour.length;
        int[] route = new int[n + 1];
        System.arraycopy(tour, 0, route, 0, n);
        route[n] = start;
        String err = DatasetLoader.validateRoute(route, n);
        if (err != null) {
            throw new IllegalStateException("ruta " + who + " invalida: " + err);
        }
        if (tour[0] != start) {
            throw new IllegalStateException("ruta " + who
                    + " no empieza en la ciudad de inicio " + start + ": " + tour[0]);
        }
        double check = DatasetLoader.tourLength(tour, dist);
        if (Math.abs(check - reportedCost) > 1e-6) {
            throw new IllegalStateException("distancia " + who
                    + " no coincide: " + check + " vs " + reportedCost);
        }
    }

    /** Nombre del dataset a partir de la ruta del archivo (wg59, uscap, sgb128). */
    static String datasetName(String xyPath) {
        return new File(xyPath).getName().replace("_xy.txt", "");
    }

    /** Ultimo componente del prefijo de salida: ../resultados-java/wg59 -> wg59. */
    static String baseName(String outPrefix) {
        return new File(outPrefix).getName();
    }

    /** Abre un archivo de salida, creando antes la carpeta si no existe. */
    static PrintWriter openWriter(String path) throws IOException {
        ensureParent(path);
        return new PrintWriter(new FileWriter(path));
    }

    /** Crea la carpeta del archivo si no existe. */
    static void ensureParent(String path) {
        File parent = new File(path).getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
    }

    static void writeConvergenceCsv(String path, double[] convergence,
                                    double[] iterationBest) throws IOException {
        try (PrintWriter w = openWriter(path)) {
            w.println("iteration,best_cost_so_far,iteration_best");
            for (int i = 0; i < convergence.length; i++) {
                w.printf("%d,%.6f,%.6f%n", i + 1, convergence[i], iterationBest[i]);
            }
        }
    }

    /** Dibujo de la ruta final, el mismo que muestra VisorTSP. */
    static void writeRutaPng(String path, double[][] coords, int[] tour, int start)
            throws IOException {
        int[] ruta = new int[tour.length + 1];
        System.arraycopy(tour, 0, ruta, 0, tour.length);
        ruta[tour.length] = start;
        BufferedImage img = VisorTSP.pintarRuta(coords, ruta, ANCHO_PNG, ALTO_PNG, true);
        ensureParent(path);
        if (!ImageIO.write(img, "png", new File(path))) {
            throw new IOException("no se pudo escribir " + path);
        }
    }

    /** Grafica de convergencia: mejor acumulado y mejor de cada iteracion. */
    static void writeConvergencePng(String path, double[] best, double[] iterBest,
                                    String dataset) throws IOException {
        int w = 900;
        int h = 600;
        int ml = 95;
        int mr = 30;
        int mt = 60;
        int mb = 60;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, w, h);

            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < best.length; i++) {
                min = Math.min(min, Math.min(best[i], iterBest[i]));
                max = Math.max(max, Math.max(best[i], iterBest[i]));
            }
            double span = Math.max(max - min, 1e-9);
            min -= span * 0.05;
            max += span * 0.05;
            int n = best.length;

            java.awt.Font small = new java.awt.Font(java.awt.Font.SANS_SERIF,
                    java.awt.Font.PLAIN, 12);
            g.setFont(small);
            for (int t = 0; t <= 4; t++) {
                double v = min + (max - min) * t / 4.0;
                int y = py(v, min, max, h, mt, mb);
                g.setColor(new java.awt.Color(230, 230, 230));
                g.drawLine(ml, y, w - mr, y);
                g.setColor(java.awt.Color.DARK_GRAY);
                g.drawString(String.format(Locale.US, "%.0f", v), 8, y + 4);
            }
            // Eje X: iteraciones.
            g.setColor(java.awt.Color.DARK_GRAY);
            g.drawLine(ml, h - mb, w - mr, h - mb);
            for (int t = 0; t <= 4; t++) {
                int it = 1 + (n - 1) * t / 4;
                int x = px(it, n, ml, w, mr);
                g.drawString(String.valueOf(it), x - 10, h - mb + 20);
            }

            // Serie 1: mejor de cada iteracion (gris fino).
            g.setColor(new java.awt.Color(150, 150, 150));
            for (int i = 0; i < n - 1; i++) {
                g.drawLine(px(i, n, ml, w, mr), py(iterBest[i], min, max, h, mt, mb),
                        px(i + 1, n, ml, w, mr), py(iterBest[i + 1], min, max, h, mt, mb));
            }
            // Serie 2: mejor acumulado (azul grueso).
            g.setColor(java.awt.Color.BLUE);
            for (int i = 0; i < n - 1; i++) {
                int x1 = px(i, n, ml, w, mr);
                int y1 = py(best[i], min, max, h, mt, mb);
                int x2 = px(i + 1, n, ml, w, mr);
                int y2 = py(best[i + 1], min, max, h, mt, mb);
                g.drawLine(x1, y1, x2, y2);
            }

            // Titulo y leyenda.
            g.setColor(java.awt.Color.BLACK);
            g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 16));
            g.drawString("Convergencia ACO — " + dataset + " (" + n + " iteraciones)",
                    ml, 32);
            g.setFont(small);
            g.setColor(java.awt.Color.BLUE);
            g.fillRect(w - mr - 210, 44, 14, 10);
            g.setColor(java.awt.Color.BLACK);
            g.drawString("best_cost_so_far", w - mr - 190, 53);
            g.setColor(new java.awt.Color(150, 150, 150));
            g.fillRect(w - mr - 90, 44, 14, 10);
            g.setColor(java.awt.Color.BLACK);
            g.drawString("iteration_best", w - mr - 70, 53);
            g.drawString("iteracion", w / 2 - 25, h - 18);
        } finally {
            g.dispose();
        }
        ensureParent(path);
        if (!ImageIO.write(img, "png", new File(path))) {
            throw new IOException("no se pudo escribir " + path);
        }
    }

    private static int px(int i, int n, int ml, int w, int mr) {
        return (int) Math.round(ml + (w - ml - mr) * (n <= 1 ? 0 : (double) i / (n - 1)));
    }

    private static int py(double v, double min, double max, int h, int mt, int mb) {
        return (int) Math.round((h - mb) - (v - min) / Math.max(max - min, 1e-9)
                * (h - mt - mb));
    }

    /** JSON de resultado ACO. */
    static void writeResultJson(String path, String dataset, int n, Aco.Result res,
                                double nnCost, long[] seedsTried, String seedSelection,
                                String base) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"dataset\": \"").append(dataset).append("\",\n");
        sb.append("  \"n_cities\": ").append(n).append(",\n");
        sb.append("  \"algorithm\": \"ACO (Ant System, Dorigo)\",\n");
        sb.append("  \"parameters\": {\"alpha\": ").append(res.alpha)
                .append(", \"beta\": ").append(res.beta)
                .append(", \"rho\": ").append(res.rho)
                .append(", \"Q\": ").append(res.q)
                .append(", \"n_ants\": ").append(res.nAnts)
                .append(", \"seed\": ").append(res.seed)
                .append(", \"start_city\": ").append(res.start)
                .append(", \"iterations\": ").append(res.iterations)
                .append(", \"seeds_tried\": [");
        appendLongs(sb, seedsTried);
        sb.append("], \"seed_selection\": \"").append(seedSelection).append("\"},\n");
        sb.append("  \"best_route\": ").append(routeJson(res.bestTour, res.start)).append(",\n");
        sb.append("  \"best_distance\": ").append(res.bestCost).append(",\n");
        sb.append("  \"nearest_neighbour_distance\": ").append(nnCost).append(",\n");
        sb.append("  \"execution_time_seconds\": ").append(res.timeSeconds).append(",\n");
        sb.append("  \"convergence_csv\": \"").append(base).append("_convergencia.csv\",\n");
        sb.append("  \"convergence_png\": \"").append(base).append("_convergencia.png\",\n");
        sb.append("  \"route_png\": \"").append(base).append("_ruta.png\",\n");
        sb.append("  \"route_txt\": \"").append(base).append("_resultado_ruta.txt\",\n");
        sb.append("  \"report_txt\": \"").append(base).append("_reporte_tsp.txt\"\n");
        sb.append("}\n");
        try (PrintWriter w = openWriter(path)) {
            w.print(sb);
        }
    }

    /**
     * JSON de resultado ACO + 2-opt. Los tiempos van separados porque son
     * cosas distintas: el ACO (corrida de 500 iteraciones), el pulido 2-opt
     * (milisegundos) y el total.
     */
    static void writeTwoOptJson(String path, String dataset, int n, Aco.Result aco,
                                TwoOpt.Result opt, double improvement, String base)
            throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"dataset\": \"").append(dataset).append("\",\n");
        sb.append("  \"n_cities\": ").append(n).append(",\n");
        sb.append("  \"algorithm\": \"ACO (Ant System, Dorigo) + 2-opt\",\n");
        sb.append("  \"parameters\": {\"alpha\": ").append(aco.alpha)
                .append(", \"beta\": ").append(aco.beta)
                .append(", \"rho\": ").append(aco.rho)
                .append(", \"Q\": ").append(aco.q)
                .append(", \"n_ants\": ").append(aco.nAnts)
                .append(", \"seed\": ").append(aco.seed)
                .append(", \"start_city\": ").append(aco.start)
                .append(", \"iterations\": ").append(aco.iterations)
                .append(", \"seeds_tried\": [");
        appendLongs(sb, SEEDS_TRIED);
        sb.append("], \"seed_selection\": \"").append(SEL_PROTOCOL).append("\"},\n");
        sb.append("  \"start_city\": ").append(aco.start).append(",\n");
        sb.append("  \"best_route\": ").append(routeJson(opt.tour, aco.start)).append(",\n");
        sb.append("  \"best_distance\": ").append(opt.cost).append(",\n");
        sb.append("  \"aco_only_distance\": ").append(aco.bestCost).append(",\n");
        sb.append("  \"improvement_absolute\": ").append(aco.bestCost - opt.cost).append(",\n");
        sb.append("  \"improvement_percent\": ").append(improvement).append(",\n");
        sb.append("  \"n_swaps\": ").append(opt.swaps).append(",\n");
        sb.append("  \"aco_execution_time_seconds\": ").append(aco.timeSeconds).append(",\n");
        sb.append("  \"two_opt_execution_time_seconds\": ").append(opt.timeSeconds).append(",\n");
        sb.append("  \"total_execution_time_seconds\": ")
                .append(aco.timeSeconds + opt.timeSeconds).append(",\n");
        sb.append("  \"convergence_csv\": \"").append(base).append("_convergencia.csv\",\n");
        sb.append("  \"convergence_png\": \"").append(base).append("_convergencia.png\",\n");
        sb.append("  \"route_png\": \"").append(base).append("_ruta.png\",\n");
        sb.append("  \"route_txt\": \"").append(base).append("_resultado_2opt_ruta.txt\",\n");
        sb.append("  \"report_txt\": \"").append(base).append("_reporte_tsp.txt\",\n");
        sb.append("  \"route_validated\": true\n");
        sb.append("}\n");
        try (PrintWriter w = openWriter(path)) {
            w.print(sb);
        }
    }

    /**
     * Reporte legible del experimento, con todo lo que hay que poder
     * defender: datos, ciudad de inicio, parametros, semillas, resultados,
     * validacion y lista de archivos generados. Si `opt` es null todavia no
     * se aplico 2-opt (modos run/protocol).
     */
    static void writeReporte(String path, String xyPath, String dataset, int n,
                             int start, double nnCost, Aco.Result res,
                             TwoOpt.Result opt, long[] seedsTried,
                             String seedSelection) throws IOException {
        String base = new File(path).getName().replace("_reporte_tsp.txt", "");
        StringBuilder sb = new StringBuilder();
        char[] iguales = new char[72];
        java.util.Arrays.fill(iguales, '=');
        String linea = new String(iguales); // Java 8: sin String.repeat
        sb.append(linea).append('\n');
        sb.append(" REPORTE TSP — ACO (Ant System, Dorigo)");
        if (opt != null) {
            sb.append(" + 2-opt");
        }
        sb.append('\n').append(linea).append('\n');
        sb.append("Fecha                : ")
                .append(LocalDateTime.now().withNano(0)).append('\n');
        sb.append("Dataset              : ").append(dataset)
                .append(" (").append(n).append(" ciudades)\n");
        sb.append("Archivo              : ").append(xyPath).append('\n');
        sb.append("Ciudad de inicio     : ").append(start).append('\n');
        sb.append("Parametros           : alpha=").append(res.alpha)
                .append(", beta=").append(res.beta)
                .append(", rho=").append(res.rho)
                .append(", Q=").append(res.q)
                .append(", hormigas=").append(res.nAnts).append('\n');
        sb.append("Iteraciones          : ").append(res.iterations).append('\n');
        sb.append("Semillas probadas    : [");
        appendLongs(sb, seedsTried);
        sb.append("]\n");
        sb.append("Seleccion de semilla : ").append(seedSelection).append('\n');
        sb.append("Semilla usada        : ").append(res.seed).append('\n');
        sb.append('\n');
        sb.append("Resultados\n");
        sb.append(String.format(Locale.US, "  Vecino mas cercano : %.6f%n", nnCost));
        sb.append(String.format(Locale.US,
                "  ACO                : %.6f  (mejora %.2f %%, %.3f s)%n",
                res.bestCost, 100.0 * (nnCost - res.bestCost) / nnCost,
                res.timeSeconds));
        if (opt != null) {
            sb.append(String.format(Locale.US,
                    "  ACO + 2-opt        : %.6f  (mejora %.2f %% vs ACO, %d swaps, %.6f s)%n",
                    opt.cost, 100.0 * (res.bestCost - opt.cost) / res.bestCost,
                    opt.swaps, opt.timeSeconds));
            sb.append(String.format(Locale.US, "  Total de tiempos   : %.3f s%n",
                    res.timeSeconds + opt.timeSeconds));
        }
        sb.append("  Ruta validada      : si (permutacion completa y costo recalculado)\n");
        sb.append('\n');
        sb.append("Ruta ").append(opt != null ? "final (2-opt)" : "(ACO)").append(":\n  ");
        int[] tour = opt != null ? opt.tour : res.bestTour;
        // El string de la ruta va troceado en lineas de 12 ciudades.
        String[] ciudades = DatasetLoader.routeToString(tour).split(" -> ");
        for (int i = 0; i < ciudades.length; i++) {
            if (i > 0) {
                sb.append(i % 12 == 0 ? "\n  " : " -> ");
            }
            sb.append(ciudades[i]);
        }
        sb.append('\n').append('\n');
        sb.append("Archivos generados\n");
        sb.append("  ").append(base).append("_convergencia.csv\n");
        sb.append("  ").append(base).append("_convergencia.png\n");
        sb.append("  ").append(base).append("_resultado.json\n");
        sb.append("  ").append(base).append("_resultado_ruta.txt\n");
        if (opt != null) {
            sb.append("  ").append(base).append("_resultado_2opt.json\n");
            sb.append("  ").append(base).append("_resultado_2opt_ruta.txt\n");
        }
        sb.append("  ").append(base).append("_ruta.png\n");
        sb.append("  ").append(base).append("_reporte_tsp.txt\n");
        sb.append(linea).append('\n');
        try (PrintWriter w = openWriter(path)) {
            w.print(sb);
        }
    }

    /**
     * Ruta, un indice por linea (incluido el de cierre), para que VisorTSP
     * la lea sin un parser JSON.
     */
    static void writeRouteTxt(String path, int[] tour, int start) throws IOException {
        try (PrintWriter pw = openWriter(path)) {
            for (int c : tour) {
                pw.println(c);
            }
            pw.println(start); // regreso al inicio
        }
    }

    /** Ruta como arreglo JSON, con el cierre de regreso incluido. */
    static String routeJson(int[] tour, int start) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < tour.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(tour[i]);
        }
        sb.append(", ").append(start).append("]");
        return sb.toString();
    }

    private static void appendLongs(StringBuilder sb, long[] vals) {
        for (int i = 0; i < vals.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(vals[i]);
        }
    }
}
