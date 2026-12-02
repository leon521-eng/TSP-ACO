package aco;

import java.util.Random;

/**
 * ACO (Ant Colony Optimization, Ant System de Dorigo) implementado desde
 * cero para el Proyecto Final III — TSP con Metaheurísticas.
 *
 * Mismas formulas, mismos parametros y mismo orden de operaciones que la
 * version en Python del proyecto, con un generador aleatorio propio
 * (java.util.Random con semilla), asi que una corrida dada es siempre
 * reproducible.
 *
 * Parametros clasicos de Dorigo (segun la guia de teoria):
 *     alpha = 1  (peso de la feromona)
 *     beta  = 5  (peso de la heuristica eta = 1/d)
 *     rho   = 0.5 (evaporacion)
 *     Q     = 100 (constante de deposito)
 *     m     = n  (m = n hormigas; todas parten de la ciudad de inicio)
 * Ciudad de inicio: parametro `start` (por defecto 0, para comparabilidad).
 * Feromona inicial: tau0 = m / L_NN (costo del vecino mas cercano).
 */
public class Aco {

    public static final double ALPHA = 1.0;
    public static final double BETA = 5.0;
    public static final double RHO = 0.5;
    public static final double Q = 100.0;

    /** Resultado de una corrida del ACO. */
    public static class Result {
        public int[] bestTour;        // longitud n, empieza en `start`, sin repetir el inicio
        public double bestCost;
        public double[] convergence;  // mejor costo acumulado por iteracion
        public double[] iterationBest; // mejor costo de cada iteracion suelta
        public int iterations;
        public double timeSeconds;
        public double tau0;
        public double alpha, beta, rho, q;
        public int nAnts;
        public long seed;
        public int start;
    }

    /** Resultado del vecino mas cercano. */
    public static class NnResult {
        public int[] tour;
        public double cost;
    }

    /**
     * Tour voraz: desde `start`, siempre a la ciudad no visitada mas cercana.
     * En empates de distancia gana el indice menor (se recorre j = 0..n-1),
     * asi que el resultado es determinista.
     */
    public static NnResult nearestNeighbour(double[][] dist, int start) {
        int n = dist.length;
        boolean[] visited = new boolean[n];
        int[] tour = new int[n];
        tour[0] = start;
        visited[start] = true;
        int current = start;
        for (int step = 1; step < n; step++) {
            int best = -1;
            double bestD = Double.POSITIVE_INFINITY;
            for (int j = 0; j < n; j++) {
                if (!visited[j] && dist[current][j] < bestD) {
                    bestD = dist[current][j];
                    best = j;
                }
            }
            tour[step] = best;
            visited[best] = true;
            current = best;
        }
        NnResult r = new NnResult();
        r.tour = tour;
        r.cost = DatasetLoader.tourLength(tour, dist);
        return r;
    }

    /**
     * Ejecuta el Ant System sobre la matriz de distancias `dist`,
     * con las m = n hormigas partiendo todas de la ciudad `start`.
     */
    public static Result run(double[][] dist, int nIter,
                             double alpha, double beta, double rho, double q,
                             long seed, int start) {
        return run(dist, nIter, alpha, beta, rho, q, seed, start, false);
    }

    public static Result run(double[][] dist, int nIter,
                             double alpha, double beta, double rho, double q,
                             long seed, int start, boolean verbose) {
        int n = dist.length;
        int m = n; // m = n hormigas (todas parten de `start`)
        Random rng = new Random(seed);

        // Heuristica eta = 1/d (diagonal en 0 para no elegir la misma ciudad).
        // Math.max(..., 1e-12): si dos ciudades distintas cayeran en las mismas
        // coordenadas, 1/0 daria Infinity y luego NaN en las probabilidades.
        double[][] etaBeta = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                etaBeta[i][j] = (i == j)
                        ? 0.0
                        : Math.pow(1.0 / Math.max(dist[i][j], 1e-12), beta);
            }
        }

        // Feromona inicial: tau0 = m / L_NN (Dorigo).
        double tau0 = m / nearestNeighbour(dist, start).cost;
        double[][] tau = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                tau[i][j] = tau0;
            }
        }

        int[] bestTour = null;
        double bestCost = Double.POSITIVE_INFINITY;
        double[] convergence = new double[nIter];
        double[] iterationBest = new double[nIter];
        double[][] choice = new double[n][n];
        double[] attr = new double[n]; // reutilizado en cada paso de cada hormiga
        long t0 = System.nanoTime();

        for (int it = 0; it < nIter; it++) {
            // Atractivo tau^alpha * eta^beta: dentro de una iteracion la
            // feromona no cambia, asi que se calcula una sola vez (n^2) en
            // vez de m*(n-1)*n veces. El valor numerico es identico.
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    choice[i][j] = (i == j)
                            ? 0.0
                            : Math.pow(tau[i][j], alpha) * etaBeta[i][j];
                }
            }

            // --- Construccion de tours: una hormiga a la vez ---
            int[][] tours = new int[m][n];
            double[] costs = new double[m];

            for (int k = 0; k < m; k++) {
                boolean[] visited = new boolean[n];
                int[] tour = new int[n];
                tour[0] = start;
                visited[start] = true;
                int current = start;

                for (int step = 1; step < n; step++) {
                    // Atractivo de cada ciudad: 0 si ya esta visitada.
                    double total = 0.0;
                    for (int j = 0; j < n; j++) {
                        attr[j] = visited[j] ? 0.0 : choice[current][j];
                        total += attr[j];
                    }

                    double r = rng.nextDouble();
                    int nxt = -1;
                    if (total > 0.0) {
                        // Muestreo por ruleta (inversion de la CDF): primer
                        // indice cuya probabilidad acumulada alcanza r.
                        // attr[j] > 0 garantiza que nunca se elige una ciudad
                        // visitada, ni siquiera si r == 0.0.
                        double cum = 0.0;
                        for (int j = 0; j < n; j++) {
                            cum += attr[j] / total;
                            if (attr[j] > 0.0 && cum >= r) {
                                nxt = j;
                                break;
                            }
                        }
                        if (nxt == -1) {
                            // Error de redondeo (r mayor que la suma acumulada):
                            // ultima ciudad no visitada.
                            for (int j = n - 1; j >= 0; j--) {
                                if (!visited[j]) {
                                    nxt = j;
                                    break;
                                }
                            }
                        }
                    } else {
                        // Sin opciones con atractivo (no debe pasar): reparto
                        // uniforme entre las no visitadas, con el mismo r.
                        int unvisited = 0;
                        for (int j = 0; j < n; j++) {
                            if (!visited[j]) {
                                unvisited++;
                            }
                        }
                        double cum = 0.0;
                        double p = 1.0 / Math.max(unvisited, 1);
                        for (int j = 0; j < n; j++) {
                            if (!visited[j]) {
                                cum += p;
                                if (cum >= r) {
                                    nxt = j;
                                    break;
                                }
                            }
                        }
                        if (nxt == -1) {
                            for (int j = n - 1; j >= 0; j--) {
                                if (!visited[j]) {
                                    nxt = j;
                                    break;
                                }
                            }
                        }
                    }

                    tour[step] = nxt;
                    visited[nxt] = true;
                    current = nxt;
                }
                tours[k] = tour;
                costs[k] = DatasetLoader.tourLength(tour, dist);
            }

            // --- Mejor tour de esta iteracion (y mejor de la iteracion) ---
            double bestOfIteration = Double.POSITIVE_INFINITY;
            for (int k = 0; k < m; k++) {
                if (costs[k] < bestOfIteration) {
                    bestOfIteration = costs[k];
                }
                if (costs[k] < bestCost) {
                    bestCost = costs[k];
                    bestTour = tours[k].clone();
                }
            }
            convergence[it] = bestCost;
            iterationBest[it] = bestOfIteration;

            // --- Actualizacion de feromona ---
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    tau[i][j] *= (1.0 - rho); // evaporacion en todas las aristas
                }
            }
            // Deposito: cada hormiga aporta Q/L_k en las aristas de su tour,
            // en ambos sentidos (TSP simetrico).
            for (int k = 0; k < m; k++) {
                double deposit = q / costs[k];
                int[] t = tours[k];
                for (int i = 0; i < n; i++) {
                    int from = t[i];
                    int to = t[(i + 1) % n];
                    tau[from][to] += deposit;
                    tau[to][from] += deposit;
                }
            }

            if (verbose && (it % 50 == 0 || it == nIter - 1)) {
                System.out.printf("  iter %d/%d: mejor hasta ahora = %.3f%n",
                        it + 1, nIter, bestCost);
            }
        }

        Result res = new Result();
        res.bestTour = bestTour;
        res.bestCost = bestCost;
        res.convergence = convergence;
        res.iterationBest = iterationBest;
        res.iterations = nIter;
        res.timeSeconds = (System.nanoTime() - t0) / 1e9;
        res.tau0 = tau0;
        res.alpha = alpha;
        res.beta = beta;
        res.rho = rho;
        res.q = q;
        res.nAnts = m;
        res.seed = seed;
        res.start = start;
        return res;
    }

    /** Atajo con los parametros clasicos de Dorigo y ciudad de inicio 0. */
    public static Result run(double[][] dist, int nIter, long seed) {
        return run(dist, nIter, ALPHA, BETA, RHO, Q, seed, 0);
    }
}
