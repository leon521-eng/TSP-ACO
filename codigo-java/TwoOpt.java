package aco;

/**
 * 2-opt: busqueda local por intercambio de aristas, implementada desde cero.
 *
 * Espejo exacto de two_opt.py: dado un tour, busca repetidamente el par de
 * aristas cuya eliminacion y reconexion cruzada (inversion del segmento
 * entre ambas) mas reduce el costo. Aplica esa mejor mejora y repite hasta
 * que ningun intercambio mejore el tour (optimo local 2-opt).
 *
 * El tour se representa como lista de ciudades sin repetir la ciudad de
 * inicio al final: [0, c1, c2, ..., c_{n-1}]; el regreso a 0 es implicito.
 * La ciudad 0 se mantiene fija en la posicion 0.
 */
public class TwoOpt {

    /** Resultado de la busqueda local 2-opt. */
    public static class Result {
        public int[] tour;
        public double cost;
        public int swaps;
        public double timeSeconds;
    }

    /**
     * Aplica 2-opt (mejor mejora) a `tour` hasta alcanzar un optimo local.
     * Espejo de two_opt() de two_opt.py, incluido el epsilon 1e-12 y el
     * desempate "el primer mejor encontrado gana".
     */
    public static Result polish(int[] tourIn, double[][] dist) {
        int[] tour = tourIn.clone();
        int n = tour.length;
        long t0 = System.nanoTime();
        double bestCost = DatasetLoader.tourLength(tour, dist);
        int nSwaps = 0;

        boolean improved = true;
        while (improved) {
            improved = false;
            double bestDelta = 0.0;
            int bestI = -1;
            int bestJ = -1;
            // i, j: extremos del segmento a invertir; la ciudad 0 queda fija.
            for (int i = 1; i < n - 1; i++) {
                int a = tour[i - 1];
                int b = tour[i];
                for (int j = i + 1; j < n; j++) {
                    int c = tour[j];
                    int d = tour[(j + 1) % n];
                    // Quitar (a,b) y (c,d); poner (a,c) y (b,d).
                    double delta = (dist[a][c] + dist[b][d]) - (dist[a][b] + dist[c][d]);
                    if (delta < bestDelta - 1e-12) {
                        bestDelta = delta;
                        bestI = i;
                        bestJ = j;
                    }
                }
            }
            if (bestI != -1) {
                reverse(tour, bestI, bestJ);
                bestCost += bestDelta;
                nSwaps++;
                improved = true;
            }
        }

        Result r = new Result();
        r.tour = tour;
        r.cost = bestCost;
        r.swaps = nSwaps;
        r.timeSeconds = (System.nanoTime() - t0) / 1e9;
        return r;
    }

    /** Invierte el segmento tour[i..j] en su lugar. */
    private static void reverse(int[] tour, int i, int j) {
        while (i < j) {
            int tmp = tour[i];
            tour[i] = tour[j];
            tour[j] = tmp;
            i++;
            j--;
        }
    }
}
