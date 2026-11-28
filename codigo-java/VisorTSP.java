package aco;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Visor grafico de la ruta final (Swing, incluido en el JDK).
 * Lee las coordenadas con DatasetLoader y la ruta desde
 * <dataset>_resultado_2opt_ruta.txt (que escribe Main en modo polish).
 * La longitud se recalcula con tourLength; no se copia del JSON.
 *
 * Uso (desde codigo-java/): java aco.VisorTSP
 */
public class VisorTSP {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("TSP — Visor de ruta (ACO + 2-opt)");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            PanelRuta panel = new PanelRuta();
            JComboBox<String> selector = new JComboBox<>(
                    new String[]{"wg59", "uscap", "sgb128"});
            JLabel info = new JLabel(" ");
            selector.addActionListener(e ->
                    panel.cargar((String) selector.getSelectedItem(), info));
            frame.add(selector, BorderLayout.NORTH);
            frame.add(panel, BorderLayout.CENTER);
            frame.add(info, BorderLayout.SOUTH);
            frame.setSize(900, 700);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.cargar("wg59", info);
        });
    }
}

class PanelRuta extends JPanel {
    private static final int MARGEN = 40;
    private double[][] xy;
    private int[] ruta;          // con el 0 final, longitud n+1
    private double minX, maxX, minY, maxY;

    void cargar(String dataset, JLabel info) {
        try {
            double[][] coords = DatasetLoader.loadXy("../datos/" + dataset + "_xy.txt");
            List<String> lineas = Files.readAllLines(Paths.get(
                    "../resultados-java/" + dataset + "_resultado_2opt_ruta.txt"));
            List<Integer> valores = new ArrayList<>();
            for (String l : lineas) {
                if (!l.trim().isEmpty()) {
                    valores.add(Integer.parseInt(l.trim()));
                }
            }
            int[] r = new int[valores.size()];
            for (int i = 0; i < r.length; i++) {
                r[i] = valores.get(i);
            }
            String err = DatasetLoader.validateRoute(r, coords.length);
            if (err != null) {
                throw new IllegalStateException("ruta invalida: " + err);
            }
            double[][] dist = DatasetLoader.distanceMatrix(coords);
            double costo = DatasetLoader.tourLength(Arrays.copyOf(r, r.length - 1), dist);

            xy = coords;
            ruta = r;
            minX = maxX = coords[0][0];
            minY = maxY = coords[0][1];
            for (double[] p : coords) {
                minX = Math.min(minX, p[0]);
                maxX = Math.max(maxX, p[0]);
                minY = Math.min(minY, p[1]);
                maxY = Math.max(maxY, p[1]);
            }
            info.setText(dataset.toUpperCase(Locale.ROOT) + " — " + coords.length
                    + " ciudades — longitud total: " + String.format(Locale.US, "%.3f", costo));
        } catch (IOException | RuntimeException ex) {
            info.setText("Error: " + ex.getMessage());
            xy = null;
            ruta = null;
        }
        repaint();
    }

    private double escala() {
        double ancho = Math.max(maxX - minX, 1e-9);
        double alto = Math.max(maxY - minY, 1e-9);
        return Math.min((getWidth() - 2.0 * MARGEN) / ancho,
                        (getHeight() - 2.0 * MARGEN) / alto);
    }

    private int px(int i, double esc) {
        return (int) Math.round(MARGEN + (xy[i][0] - minX) * esc);
    }

    // El eje Y se invierte: en pantalla crece hacia abajo.
    private int py(int i, double esc) {
        return (int) Math.round(getHeight() - MARGEN - (xy[i][1] - minY) * esc);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (xy == null || ruta == null) {
            return;
        }
        ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        double esc = escala();
        g.setColor(Color.BLUE);
        for (int i = 0; i < ruta.length - 1; i++) {
            g.drawLine(px(ruta[i], esc), py(ruta[i], esc),
                       px(ruta[i + 1], esc), py(ruta[i + 1], esc));
        }
        for (int i = 0; i < xy.length; i++) {
            g.setColor(i == 0 ? Color.RED : Color.BLACK);
            g.fillOval(px(i, esc) - 4, py(i, esc) - 4, 8, 8);
            g.drawString(String.valueOf(i), px(i, esc) + 6, py(i, esc) - 6);
        }
    }
}
