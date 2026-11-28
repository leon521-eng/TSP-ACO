package aco;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Locale;

/**
 * Corredor del ACO en Java. Espejo de run_dataset.py / run_sgb128.py
 * (protocolo de 5 semillas) y de two_opt.py (pulido 2-opt).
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
 *       Una corrida ACO con la semilla indicada. Escribe
 *       <prefijo>_convergencia.csv y <prefijo>_resultado.json (en el JSON,
 *       seeds_tried = [semilla] y seed_selection = "semilla manual").
 *
 *   java aco.Main protocol <archivo_xy> <prefijo_salida>
 *       Semillas [1, 7, 42, 123, 2026] a 300 iteraciones, se queda con la
 *       mejor y la re-corre a 500 iteraciones. Escribe el CSV y el JSON de
 *       la corrida final (seed_selection = "mejor de 5 semillas").
 *
 *   java aco.Main polish <archivo_xy> <prefijo_salida>
 *       Igual que protocol y ademas aplica 2-opt al mejor tour.
 *       Escribe tambien <prefijo>_resultado_2opt.json y
 *       <prefijo>_resultado_2opt_ruta.txt (para aco.VisorTSP).
 *
 * Ejemplo completo:
 *   java aco.Main polish ../datos/wg59_xy.txt ../resultados-java/wg59
 */
public class Main {

    static final long[] SEEDS_TRIED = {1, 7, 42, 123, 2026};
    static final String SEL_PROTOCOL = "mejor de 5 semillas";
    static final String SEL_MANUAL = "semilla manual";

    public static void main(String[] args) throws IOException {
        // Punto decimal en cualquier sistema (CSV y mensajes con "1098.961").
        Locale.setDefault(Locale.US);
        if (args.length == 0) {
            usage();
            return;
        }
        switch (args[0]) {
            case "verify":
                VerifySmall.main(new String[0]);
                break;
            case "run": {
                require(args, 5, "run <archivo_xy> <iteraciones> <semilla> <prefijo_salida>");
                String xy = args[1];
                int iters = Integer.parseInt(args[2]);
                long seed = Long.parseLong(args[3]);
                runSingle(xy, iters, seed, args[4], new long[]{seed}, SEL_MANUAL);
                break;
            }
            case "protocol": {
                require(args, 3, "protocol <archivo_xy> <prefijo_salida>");
                runProtocol(args[1], args[2], false);
                break;
            }
            case "polish": {
                require(args, 3, "polish <archivo_xy> <prefijo_salida>");
                runProtocol(args[1], args[2], true);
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
        System.out.println("  java aco.Main run <archivo_xy> <iteraciones> <semilla> <prefijo_salida>");
        System.out.println("  java aco.Main protocol <archivo_xy> <prefijo_salida>");
        System.out.println("  java aco.Main polish <archivo_xy> <prefijo_salida>");
    }

    private static void require(String[] args, int n, String usage) {
        if (args.length < n) {
            System.out.println("Uso: java aco.Main " + usage);
            System.exit(1);
        }
    }

    /**
     * Una corrida ACO: carga, vecino mas cercano, ACO, validacion de la
     * ruta y escritura de CSV + JSON. `seedsTried` y `seedSelection` solo
     * describen en el JSON como se eligio la semilla.
     */
    static Aco.Result runSingle(String xyPath, int iters, long seed, String outPrefix,
                                long[] seedsTried, String seedSelection)
            throws IOException {
        double[][] coords = DatasetLoader.loadXy(xyPath);
        int n = coords.length;
        String dataset = datasetName(xyPath);
        System.out.printf("[%s] %d ciudades, %d iteraciones, semilla %d%n",
                dataset, n, iters, seed);
        double[][] dist = DatasetLoader.distanceMatrix(coords);

        Aco.NnResult nn = Aco.nearestNeighbour(dist, 0);
        System.out.printf("[%s] vecino mas cercano: %.3f%n", dataset, nn.cost);

        Aco.Result res = Aco.run(dist, iters, Aco.ALPHA, Aco.BETA, Aco.RHO, Aco.Q,
                seed, 0, true);
        System.out.printf("[%s] ACO: mejor costo %.3f en %.1f s  (mejora vs NN: %.1f%%)%n",
                dataset, res.bestCost, res.timeSeconds,
                100.0 * (nn.cost - res.bestCost) / nn.cost);

        // Control de integridad: nunca se guarda una ruta invalida.
        checkTour(res.bestTour, res.bestCost, dist, "ACO");

        writeConvergenceCsv(outPrefix + "_convergencia.csv", res.convergence);
        writeResultJson(outPrefix + "_resultado.json", dataset, n, res, nn.cost,
                seedsTried, seedSelection);
        System.out.printf("[%s] guardado: %s_convergencia.csv, %s_resultado.json%n",
                dataset, outPrefix, outPrefix);
        return res;
    }

    /**
     * Protocolo de 5 semillas a 300 iteraciones; la mejor se re-corre a 500.
     * Si polish=true, ademas aplica 2-opt al mejor tour final.
     *
     * Como java.util.Random con la misma semilla es determinista, las
     * primeras 300 iteraciones de la re-corrida repiten las de la prueba,
     * asi que el resultado a 500 nunca es peor que el de 300.
     */
    static void runProtocol(String xyPath, String outPrefix, boolean polish)
            throws IOException {
        double[][] coords = DatasetLoader.loadXy(xyPath);
        int n = coords.length;
        String dataset = datasetName(xyPath);
        double[][] dist = DatasetLoader.distanceMatrix(coords);
        double nnCost = Aco.nearestNeighbour(dist, 0).cost;
        System.out.printf("[%s] %d ciudades — protocolo 5 semillas a 300 iters "
                + "(NN: %.3f)%n", dataset, n, nnCost);

        long bestSeed = SEEDS_TRIED[0];
        double bestCost = Double.POSITIVE_INFINITY;
        for (long seed : SEEDS_TRIED) {
            Aco.Result r = Aco.run(dist, 300, Aco.ALPHA, Aco.BETA, Aco.RHO, Aco.Q,
                    seed, 0, false);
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
                SEEDS_TRIED, SEL_PROTOCOL);

        if (polish) {
            TwoOpt.Result opt = TwoOpt.polish(res.bestTour, dist);
            checkTour(opt.tour, opt.cost, dist, "2-opt");
            double improvement = 100.0 * (res.bestCost - opt.cost) / res.bestCost;
            writeTwoOptJson(outPrefix + "_resultado_2opt.json", dataset, n, res,
                    opt, improvement);
            writeRouteTxt(outPrefix + "_resultado_2opt_ruta.txt", opt.tour);
            System.out.printf("[%s] ACO %.3f -> 2-opt %.3f (mejora %.2f%%, %d swaps, %.2f s)%n",
                    dataset, res.bestCost, opt.cost, improvement,
                    opt.swaps, opt.timeSeconds);
        }
    }

    /**
     * Valida una ruta antes de guardarla: debe ser una permutacion valida
     * (validateRoute) y su costo, recalculado desde cero, debe coincidir
     * con el que reporta el algoritmo. Si no, lanza excepcion.
     */
    static void checkTour(int[] tour, double reportedCost, double[][] dist, String who) {
        int n = tour.length;
        int[] route = new int[n + 1];
        System.arraycopy(tour, 0, route, 0, n);
        route[n] = 0;
        String err = DatasetLoader.validateRoute(route, n);
        if (err != null) {
            throw new IllegalStateException("ruta " + who + " invalida: " + err);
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

    /** Abre un archivo de salida, creando antes la carpeta si no existe. */
    static PrintWriter openWriter(String path) throws IOException {
        File parent = new File(path).getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        return new PrintWriter(new FileWriter(path));
    }

    static void writeConvergenceCsv(String path, double[] convergence)
            throws IOException {
        try (PrintWriter w = openWriter(path)) {
            w.println("iteration,best_cost_so_far");
            for (int i = 0; i < convergence.length; i++) {
                w.printf("%d,%.6f%n", i + 1, convergence[i]);
            }
        }
    }

    /** JSON de resultado ACO con los mismos campos que la version Python. */
    static void writeResultJson(String path, String dataset, int n, Aco.Result res,
                                double nnCost, long[] seedsTried, String seedSelection)
            throws IOException {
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
        for (int i = 0; i < seedsTried.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(seedsTried[i]);
        }
        sb.append("], \"seed_selection\": \"").append(seedSelection).append("\"},\n");
        sb.append("  \"best_route\": ").append(routeJson(res.bestTour)).append(",\n");
        sb.append("  \"best_distance\": ").append(res.bestCost).append(",\n");
        sb.append("  \"nearest_neighbour_distance\": ").append(nnCost).append(",\n");
        sb.append("  \"execution_time_seconds\": ").append(res.timeSeconds).append(",\n");
        String csvName = new File(path).getName()
                .replace("_resultado.json", "_convergencia.csv");
        sb.append("  \"convergence_csv\": \"").append(csvName).append("\"\n");
        sb.append("}\n");
        try (PrintWriter w = openWriter(path)) {
            w.print(sb);
        }
    }

    /** JSON de resultado ACO + 2-opt con los mismos campos que two_opt.py. */
    static void writeTwoOptJson(String path, String dataset, int n, Aco.Result aco,
                                TwoOpt.Result opt, double improvement)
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
        for (int i = 0; i < SEEDS_TRIED.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(SEEDS_TRIED[i]);
        }
        sb.append("], \"seed_selection\": \"").append(SEL_PROTOCOL).append("\"},\n");
        sb.append("  \"start_city\": 0,\n");
        sb.append("  \"best_route\": ").append(routeJson(opt.tour)).append(",\n");
        sb.append("  \"best_distance\": ").append(opt.cost).append(",\n");
        sb.append("  \"aco_only_distance\": ").append(aco.bestCost).append(",\n");
        sb.append("  \"improvement_absolute\": ").append(aco.bestCost - opt.cost).append(",\n");
        sb.append("  \"improvement_percent\": ").append(improvement).append(",\n");
        sb.append("  \"n_swaps\": ").append(opt.swaps).append(",\n");
        sb.append("  \"execution_time_seconds\": ").append(opt.timeSeconds).append(",\n");
        sb.append("  \"route_validated\": true\n");
        sb.append("}\n");
        try (PrintWriter w = openWriter(path)) {
            w.print(sb);
        }
    }

    /**
     * Ruta pulida, un indice por linea (incluido el 0 de regreso), para que
     * VisorTSP la lea sin un parser JSON. Se escribe junto al JSON del 2-opt.
     */
    static void writeRouteTxt(String path, int[] tour) throws IOException {
        try (PrintWriter pw = openWriter(path)) {
            for (int c : tour) {
                pw.println(c);
            }
            pw.println(0); // regreso al inicio
        }
    }

    /** Ruta como arreglo JSON, con el 0 final de regreso incluido. */
    static String routeJson(int[] tour) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < tour.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(tour[i]);
        }
        sb.append(", 0]");
        return sb.toString();
    }
}
