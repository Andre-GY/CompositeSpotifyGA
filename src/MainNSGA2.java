import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Corrida unica de NSGA-II para inspeccion manual (espejo de {@link Main}).
 * Imprime el frente de Pareto final (intra, inter por solucion), su tamano y el
 * hypervolume. Sirve para sanity-check: los puntos deben ser mutuamente no
 * dominados y |frente| <= poblacion.
 *
 *   java -cp build MainNSGA2 config_nsga2.properties
 */
public class MainNSGA2 {

    public static void main(String[] args) throws IOException {
        String ruta = (args.length > 0) ? args[0] : "config_nsga2.properties";
        Config cfg;
        if (new File(ruta).exists()) {
            cfg = new Config(ruta);
            System.out.println("Configuracion cargada de: " + ruta);
        } else {
            cfg = new Config();
            System.out.println("Sin archivo de configuracion (" + ruta + "); usando valores por defecto.");
        }

        System.out.println("Cargando catalogo...");
        Catalogo catalogo = new Catalogo();
        catalogo.setRandom(cfg.rnd());
        long tCarga = System.nanoTime();
        catalogo.cargar(cfg.dataDir());
        System.out.println("Catalogo cargado: " + catalogo.tamano() + " canciones");
        System.out.println("---------------------------------");
        System.out.println("NSGA-II (multiobjetivo: intra y inter, ambos a maximizar)");
        System.out.println("  poblacion      = " + cfg.poblacion());
        System.out.println("  generaciones   = " + cfg.generaciones());
        System.out.println("  inicializacion = " + cfg.inicializacion());
        System.out.println("  cruzamiento    = " + cfg.cruzamiento() + " (p=" + cfg.probCruzamiento() + ")");
        System.out.println("  mutacion       = " + cfg.mutacion() + " (p=" + cfg.probMutacion() + ")");
        System.out.println("---------------------------------");

        NSGA2 nsga = new NSGA2(catalogo, cfg);
        nsga.getTiempos().sumar(Tiempos.Etapa.CARGA_DATOS, tCarga);

        long t0 = System.currentTimeMillis();
        List<Individuo> frente = nsga.ejecutar();
        long tiempo = System.currentTimeMillis() - t0;

        double refIntra = cfg.getDouble("hv.refIntra", 0.0);
        double refInter = cfg.getDouble("hv.refInter", 0.0);
        double hv = Metricas.hypervolume2D(frente, refIntra, refInter);

        // Ordenar por intra para leer el trade-off de un vistazo.
        frente.sort((a, b) -> Float.compare(a.getIntra(), b.getIntra()));

        System.out.println("---------------------------------");
        System.out.println("FRENTE DE PARETO FINAL");
        System.out.println("Soluciones no dominadas : " + frente.size());
        System.out.println("Hypervolume (ref " + refIntra + "," + refInter + ") : " + hv);
        System.out.println("Tiempo total            : " + tiempo + " ms");
        System.out.println("---------------------------------");
        System.out.println("TIEMPO POR ETAPA");
        System.out.print(nsga.getTiempos().reporte());
        System.out.println("---------------------------------");
        System.out.printf("%-4s %-14s %-14s%n", "#", "intra", "inter");
        int idx = 0;
        for (Individuo ind : frente) {
            System.out.printf("%-4d %-14.4f %-14.4f%n", idx++, ind.getIntra(), ind.getInter());
        }

        verificarFrente(frente, catalogo, cfg);

        // Opcional: exportar las soluciones del frente (cancion -> bundle), p. ej. como
        // solucion inicial del modelo exacto en AMPL (ampl/resolver_epsilon.py).
        String salida = cfg.getStr("frente.salida", "");
        if (!salida.isEmpty()) {
            try (java.io.PrintWriter pw = new java.io.PrintWriter(salida, "UTF-8")) {
                pw.println("sol,intra,inter,bundle,track_id");
                for (int s = 0; s < frente.size(); s++) {
                    Individuo ind = frente.get(s);
                    for (int b = 0; b < ind.getKBundles(); b++) {
                        for (Cancion c : ind.getBundle(b).getCanciones()) {
                            pw.println(s + "," + ind.getIntra() + "," + ind.getInter() + "," + (b + 1) + "," + c.getTrackId());
                        }
                    }
                }
            }
            System.out.println("Frente exportado a: " + salida);
        }
    }

    /**
     * Verifica la factibilidad de TODAS las soluciones del frente (reusa
     * {@link Main#verificarFactibilidad}). Imprime una tabla con una fila por solucion y el
     * detalle completo (R1..R7) de los dos extremos y una solucion intermedia; si alguna
     * solucion no es factible, tambien se imprime el detalle de la primera que falle.
     */
    static void verificarFrente(List<Individuo> frente, Catalogo cat, Config cfg) {
        System.out.println("=================================");
        System.out.println("FACTIBILIDAD DEL FRENTE DE PARETO (" + frente.size() + " soluciones)");
        System.out.println("k = " + cfg.kBundles() + " | beta = " + cfg.presupuestoMax() + " ms ("
                + (cfg.presupuestoMax() / 60000) + " min) por bundle | duracion minima = "
                + (cfg.duracionMinBundle() / 60000) + " min | alfa = artistas unicos por bundle");
        System.out.println("=================================");
        System.out.printf("%-4s %-10s %-10s %-22s %-22s %-14s %-8s%n",
                "#", "intra", "inter", "dur. min bundle (min)", "dur. max bundle (min)", "min canciones", "factible");

        int factibles = 0;
        boolean detalleFallida = false;
        Set<Integer> conDetalle = new TreeSet<>();
        conDetalle.add(0);
        conDetalle.add(frente.size() / 2);
        conDetalle.add(frente.size() - 1);
        for (int i = 0; i < frente.size(); i++) {
            Individuo ind = frente.get(i);
            long durMax = 0, durMinima = Long.MAX_VALUE;
            int minCanciones = Integer.MAX_VALUE;
            for (Bundle b : ind.getBundles()) {
                long dur = 0;
                for (Cancion c : b.getCanciones()) dur += c.getDuracion();
                durMax = Math.max(durMax, dur);
                durMinima = Math.min(durMinima, dur);
                minCanciones = Math.min(minCanciones, b.getCanciones().size());
            }
            boolean ok = Main.verificarFactibilidad(ind, cat, cfg, false);
            if (ok) {
                factibles++;
            } else if (!detalleFallida) {
                conDetalle.add(i); // solo el detalle de la primera no factible, para no llenar la consola
                detalleFallida = true;
            }
            System.out.printf("%-4d %-10.4f %-10.4f %-22.2f %-22.2f %-14d %-8s%n",
                    i, ind.getIntra(), ind.getInter(), durMinima / 60000.0, durMax / 60000.0,
                    minCanciones, ok ? "SI" : "NO");
        }

        for (int i : conDetalle) {
            Individuo ind = frente.get(i);
            String rol = (i == 0) ? " (extremo de menor intra)"
                    : (i == frente.size() - 1) ? " (extremo de mayor intra)" : "";
            System.out.println();
            System.out.printf("--- Detalle de la solucion #%d%s: intra=%.4f | inter=%.4f%n",
                    i, rol, ind.getIntra(), ind.getInter());
            Main.verificarFactibilidad(ind, cat, cfg, true);
        }

        System.out.println("=================================");
        System.out.println("RESUMEN: " + factibles + " de " + frente.size() + " soluciones del frente son factibles");
        System.out.println(factibles == frente.size()
                ? "RESULTADO: TODO EL FRENTE ES FACTIBLE"
                : "RESULTADO: HAY SOLUCIONES NO FACTIBLES (revisar el detalle)");
    }
}
