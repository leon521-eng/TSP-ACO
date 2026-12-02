package aco;

import java.util.Locale;

/**
 * Verificacion del ACO con el ejemplo de 6 ciudades de la guia de teoria.
 *
 * Coordenadas (seccion 6 de la guia):
 *     0 = (0, 0), 1 = (1, 4), 2 = (3, 1), 3 = (4, 5), 4 = (6, 2), 5 = (7, 6)
 * Optimo verificado por enumeracion en la guia: 20.895, ruta (0,1,3,5,4,2,0).
 * Vecino mas cercano desde 0: 28.6365 (la guia de teoria lo redondea a
 * 28.637; el programa imprime 28.636). La comprobacion usa tolerancia 0.01,
 * asi que ambos valores pasan. En el ejemplo hay un empate exacto en el
 * vecino mas cercano (desde la ciudad 3, las ciudades 1 y 5 estan ambas a
 * sqrt(10)); gana el indice menor, lo que hace el calculo determinista.
 *
 * Uso:
 *     java aco.Main verify   (o java aco.VerifySmall)
 */
public class VerifySmall {

    static final double[][] COORDS = {
            {0, 0}, {1, 4}, {3, 1}, {4, 5}, {6, 2}, {7, 6}
    };

    public static void main(String[] args) {
        // Punto decimal en cualquier sistema (en algunos locales saldria "20,895").
        Locale.setDefault(Locale.US);
        double[][] dist = DatasetLoader.distanceMatrix(COORDS);

        double[] bruteForce = bruteForceOptimum(dist);
        double optCost = bruteForce[0];
        int[] optTour = new int[COORDS.length];
        for (int i = 0; i < optTour.length; i++) {
            optTour[i] = (int) bruteForce[1 + i];
        }
        System.out.printf("Fuerza bruta : costo %.3f  ruta %s  (guia: 20.895)%n",
                optCost, DatasetLoader.routeToString(optTour));

        Aco.NnResult nn = Aco.nearestNeighbour(dist, 0);
        System.out.printf("Vecino cercano: costo %.3f  ruta %s  (guia: 28.637)%n",
                nn.cost, DatasetLoader.routeToString(nn.tour));

        Aco.Result res = Aco.run(dist, 100, Aco.ALPHA, Aco.BETA, Aco.RHO, Aco.Q, 42L, 0, true);
        System.out.printf("ACO (100 it) : costo %.3f  ruta %s%n",
                res.bestCost, DatasetLoader.routeToString(res.bestTour));
        System.out.printf("Gap vs optimo: %.2f%%  | mejora vs NN: %.1f%%%n",
                100.0 * (res.bestCost - optCost) / optCost,
                100.0 * (nn.cost - res.bestCost) / nn.cost);

        boolean ok = true;
        if (Math.abs(optCost - 20.895) >= 0.01) {
            System.out.println("FALLO: el optimo no coincide con la guia");
            ok = false;
        }
        if (Math.abs(nn.cost - 28.637) >= 0.01) {
            System.out.println("FALLO: el NN no coincide con la guia");
            ok = false;
        }
        if (res.bestCost >= nn.cost) {
            System.out.println("FALLO: ACO no supero al vecino mas cercano");
            ok = false;
        }
        if (ok && Math.abs(res.bestCost - optCost) < 1e-9) {
            System.out.println("VERIFICACION OK: ACO encuentra el optimo del ejemplo");
        } else if (ok) {
            System.out.println("VERIFICACION: ACO cerca del optimo pero no exacto");
        }
        if (!ok) {
            System.exit(1);
        }
    }

    /**
     * Enumera todas las rutas distintas (permutaciones de 1..n-1 con inicio
     * fijo en 0) y devuelve {costo, tour...} del optimo.
     * Solo viable para n pequeno (n=6 -> 120 rutas).
     */
    static double[] bruteForceOptimum(double[][] dist) {
        int n = dist.length;
        int[] perm = new int[n - 1];
        for (int i = 0; i < n - 1; i++) {
            perm[i] = i + 1;
        }
        double bestCost = Double.POSITIVE_INFINITY;
        int[] bestTour = null;
        do {
            int[] tour = new int[n];
            tour[0] = 0;
            System.arraycopy(perm, 0, tour, 1, n - 1);
            double c = DatasetLoader.tourLength(tour, dist);
            if (c < bestCost) {
                bestCost = c;
                bestTour = tour.clone();
            }
        } while (nextPermutation(perm));
        double[] out = new double[1 + n];
        out[0] = bestCost;
        for (int i = 0; i < n; i++) {
            out[1 + i] = bestTour[i];
        }
        return out;
    }

    /** Siguiente permutacion lexicografica; false si era la ultima. */
    static boolean nextPermutation(int[] a) {
        int i = a.length - 2;
        while (i >= 0 && a[i] >= a[i + 1]) {
            i--;
        }
        if (i < 0) {
            return false;
        }
        int j = a.length - 1;
        while (a[j] <= a[i]) {
            j--;
        }
        int tmp = a[i];
        a[i] = a[j];
        a[j] = tmp;
        for (int lo = i + 1, hi = a.length - 1; lo < hi; lo++, hi--) {
            tmp = a[lo];
            a[lo] = a[hi];
            a[hi] = tmp;
        }
        return true;
    }
}
