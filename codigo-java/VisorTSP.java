package aco;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Visor grafico de la ruta (Swing, incluido en el JDK).
 *
 * Lee las coordenadas con DatasetLoader y la ruta desde
 * <dataset>_resultado_2opt_ruta.txt o, si no existe, desde
 * <dataset>_resultado_ruta.txt (ambos los escribe Main). La longitud se
 * recalcula con tourLength; no se copia del JSON.
 *
 * Permite ademas elegir la ciudad de inicio y ejecutar el ACO + 2-opt en
 * caliente con un SwingWorker, sin recompilar.
 *
 * Uso (desde codigo-java/): java aco.VisorTSP
 */
public class VisorTSP {

    static final String DIR_DATOS = "../datos/";
    static final String DIR_SALIDA = "../resultados-java/";
    static final String[] DATASETS = {"wg59", "uscap", "sgb128"};

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("TSP — Visor de ruta (ACO)");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            PanelRuta panel = new PanelRuta();
            JComboBox<String> selector = new JComboBox<>(DATASETS);
            JComboBox<Integer> inicio = new JComboBox<>();
            JButton ejecutar = new JButton("Ejecutar ACO desde esa ciudad");
            JLabel info = new JLabel(" ");

            selector.addActionListener(e -> {
                panel.cargar((String) selector.getSelectedItem(), info);
                rellenarInicio(inicio, panel.nCiudades());
                frame.setTitle("TSP — " + selector.getSelectedItem()
                        + " — " + panel.fuente());
            });

            ejecutar.addActionListener(e -> {
                String ds = (String) selector.getSelectedItem();
                Integer k = (Integer) inicio.getSelectedItem();
                if (k == null) {
                    info.setText("Elige una ciudad de inicio primero.");
                    return;
                }
                ejecutar.setEnabled(false);
                info.setText("Ejecutando ACO + 2-opt desde la ciudad " + k + " ...");
                new SwingWorker<Object[], Void>() {
                    @Override
                    protected Object[] doInBackground() throws Exception {
                        double[][] coords =
                                DatasetLoader.loadXy(DIR_DATOS + ds + "_xy.txt");
                        double[][] dist = DatasetLoader.distanceMatrix(coords);
                        Aco.Result r = Aco.run(dist, 500, Aco.ALPHA, Aco.BETA,
                                Aco.RHO, Aco.Q, 42L, k, false);
                        TwoOpt.Result o = TwoOpt.polish(r.bestTour, dist);
                        int[] ruta = new int[o.tour.length + 1];
                        System.arraycopy(o.tour, 0, ruta, 0, o.tour.length);
                        ruta[o.tour.length] = k;
                        String et = String.format(Locale.US,
                                "ACO + 2-opt en caliente — inicio %d — %.3f en %.1f s",
                                k, o.cost, r.timeSeconds);
                        return new Object[]{coords, ruta, et};
                    }

                    @Override
                    protected void done() {
                        try {
                            Object[] res = get();
                            @SuppressWarnings("unchecked")
                            double[][] coords = (double[][]) res[0];
                            int[] ruta = (int[]) res[1];
                            String et = (String) res[2];
                            String err = DatasetLoader.validateRoute(ruta, coords.length);
                            if (err != null) {
                                throw new IllegalStateException("ruta invalida: " + err);
                            }
                            panel.mostrar(ds, coords, ruta, et, info);
                            frame.setTitle("TSP — " + ds + " — " + panel.fuente());
                        } catch (Exception ex) {
                            info.setText("Error: " + ex.getMessage());
                        } finally {
                            ejecutar.setEnabled(true);
                        }
                    }
                }.execute();
            });

            JPanel arriba = new JPanel(new FlowLayout(FlowLayout.LEFT));
            arriba.add(new JLabel("Dataset:"));
            arriba.add(selector);
            arriba.add(new JLabel("  Ciudad de inicio:"));
            arriba.add(inicio);
            arriba.add(ejecutar);
            frame.add(arriba, BorderLayout.NORTH);
            frame.add(panel, BorderLayout.CENTER);
            frame.add(info, BorderLayout.SOUTH);
            frame.setSize(900, 700);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);

            panel.cargar("wg59", info);
            rellenarInicio(inicio, panel.nCiudades());
            frame.setTitle("TSP — wg59 — " + panel.fuente());
        });
    }

    /** Rellena el selector con 0..n-1 y deja seleccionada la 0. */
    private static void rellenarInicio(JComboBox<Integer> combo, int n) {
        Integer actual = (Integer) combo.getSelectedItem();
        combo.removeAllItems();
        for (int i = 0; i < n; i++) {
            combo.addItem(i);
        }
        if (actual != null && actual < n) {
            combo.setSelectedItem(actual);
        } else if (n > 0) {
            combo.setSelectedIndex(0);
        }
    }

    /**
     * Dibuja la ruta sobre un BufferedImage: ciudades con etiqueta, ciudad
     * de inicio en rojo y las aristas en azul. Es la misma funcion que usa
     * Main para escribir <prefijo>_ruta.png, asi la ventana y el PNG nunca
     * difieren. Escala con margen de 40 px e invierte el eje Y.
     */
    public static BufferedImage pintarRuta(double[][] xy, int[] ruta, int w, int h,
                                           boolean etiquetas) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            if (xy == null || xy.length == 0 || ruta == null || ruta.length == 0) {
                return img;
            }
            int margen = 40;
            double minX = xy[0][0];
            double maxX = xy[0][0];
            double minY = xy[0][1];
            double maxY = xy[0][1];
            for (double[] p : xy) {
                minX = Math.min(minX, p[0]);
                maxX = Math.max(maxX, p[0]);
                minY = Math.min(minY, p[1]);
                maxY = Math.max(maxY, p[1]);
            }
            double ancho = Math.max(maxX - minX, 1e-9);   // evita division por 0
            double alto = Math.max(maxY - minY, 1e-9);
            double esc = Math.min((w - 2.0 * margen) / ancho,
                    (h - 2.0 * margen) / alto);

            // px = margen + (x - minX) * esc;  py = h - margen - (y - minY) * esc
            int inicio = ruta[0];
            g.setColor(Color.BLUE);
            for (int i = 0; i < ruta.length - 1; i++) {
                g.drawLine(px(xy, ruta[i], minX, esc, margen),
                        py(xy, ruta[i], minY, esc, h, margen),
                        px(xy, ruta[i + 1], minX, esc, margen),
                        py(xy, ruta[i + 1], minY, esc, h, margen));
            }
            if (ruta[0] != ruta[ruta.length - 1]) {
                // La ruta vino sin el cierre explicito: se dibuja igual.
                g.drawLine(px(xy, ruta[ruta.length - 1], minX, esc, margen),
                        py(xy, ruta[ruta.length - 1], minY, esc, h, margen),
                        px(xy, ruta[0], minX, esc, margen),
                        py(xy, ruta[0], minY, esc, h, margen));
            }
            for (int i = 0; i < xy.length; i++) {
                g.setColor(i == inicio ? Color.RED : Color.BLACK);
                int x = px(xy, i, minX, esc, margen);
                int y = py(xy, i, minY, esc, h, margen);
                g.fillOval(x - 4, y - 4, 8, 8);
                if (etiquetas) {
                    g.drawString(String.valueOf(i), x + 6, y - 6);
                }
            }
        } finally {
            g.dispose();
        }
        return img;
    }

    private static int px(double[][] xy, int i, double minX, double esc, int margen) {
        return (int) Math.round(margen + (xy[i][0] - minX) * esc);
    }

    // El eje Y se invierte: en pantalla crece hacia abajo.
    private static int py(double[][] xy, int i, double minY, double esc, int h,
                          int margen) {
        return (int) Math.round(h - margen - (xy[i][1] - minY) * esc);
    }
}

class PanelRuta extends JPanel {
    private String dataset = "";
    private double[][] xy;
    private int[] ruta;          // con el cierre, longitud n+1
    private String fuente = "sin datos";
    private BufferedImage cache;
    private int cacheW = -1;
    private int cacheH = -1;

    /** Ciudades cargadas, o -1 si no hay datos. */
    int nCiudades() {
        return xy == null ? -1 : xy.length;
    }

    /** Descripcion corta de lo que se esta mostrando (para el titulo). */
    String fuente() {
        return fuente;
    }

    /**
     * Carga el dataset y su ruta guardada: primero la pulida con 2-opt y,
     * si no existe, la del ACO puro (modos run/protocol). Si no hay
     * ninguna, se queda sin dibujo y lo dice en `info`.
     */
    void cargar(String dataset, JLabel info) {
        try {
            double[][] coords = DatasetLoader.loadXy(
                    VisorTSP.DIR_DATOS + dataset + "_xy.txt");
            String[] candidatos = {
                    VisorTSP.DIR_SALIDA + dataset + "_resultado_2opt_ruta.txt",
                    VisorTSP.DIR_SALIDA + dataset + "_resultado_ruta.txt"
            };
            String elegido = null;
            int[] r = null;
            String error = null;
            for (String c : candidatos) {
                try {
                    r = leerRuta(c);
                    elegido = c;
                    break;
                } catch (IOException ex) {
                    error = ex.getMessage();
                }
            }
            if (r == null) {
                throw new IOException("no hay ruta guardada (" + error
                        + "); pulsa \"Ejecutar ACO desde esa ciudad\"");
            }
            String err = DatasetLoader.validateRoute(r, coords.length);
            if (err != null) {
                throw new IllegalStateException("ruta invalida: " + err);
            }
            String etiqueta = elegido.contains("_2opt_")
                    ? "ruta 2-opt guardada" : "ruta ACO guardada";
            mostrar(dataset, coords, r, etiqueta, info);
        } catch (IOException | RuntimeException ex) {
            info.setText("Error: " + ex.getMessage());
            xy = null;
            ruta = null;
            fuente = "sin datos";
            cache = null;
            repaint();
        }
    }

    /** Pinta una ruta que ya esta en memoria (cargada o recien calculada). */
    void mostrar(String dataset, double[][] coords, int[] r, String etiqueta,
                 JLabel info) {
        double[][] dist = DatasetLoader.distanceMatrix(coords);
        double costo = DatasetLoader.tourLength(
                java.util.Arrays.copyOf(r, r.length - 1), dist);
        this.dataset = dataset;
        xy = coords;
        ruta = r;
        fuente = etiqueta;
        cache = null; // invalida el cache de dibujo
        info.setText(dataset.toUpperCase(Locale.ROOT) + " — " + coords.length
                + " ciudades — inicio " + r[0] + " — longitud total: "
                + String.format(Locale.US, "%.3f", costo));
        repaint();
    }

    /** Lee un ruta.txt: un indice por linea, descartando lineas vacias. */
    private static int[] leerRuta(String path) throws IOException {
        List<String> lineas = Files.readAllLines(Paths.get(path));
        List<Integer> valores = new ArrayList<>();
        for (String l : lineas) {
            if (!l.trim().isEmpty()) {
                try {
                    valores.add(Integer.parseInt(l.trim()));
                } catch (NumberFormatException e) {
                    throw new IOException("indice no valido en " + path + ": " + l);
                }
            }
        }
        if (valores.isEmpty()) {
            throw new IOException("archivo vacio: " + path);
        }
        int[] r = new int[valores.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = valores.get(i);
        }
        return r;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (xy == null || ruta == null) {
            return;
        }
        if (cache == null || cacheW != getWidth() || cacheH != getHeight()) {
            cache = VisorTSP.pintarRuta(xy, ruta, getWidth(), getHeight(), true);
            cacheW = getWidth();
            cacheH = getHeight();
        }
        g.drawImage(cache, 0, 0, null);
    }
}
