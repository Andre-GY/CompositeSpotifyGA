import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Main {

    public static void main(String[] args) throws IOException {
        // El archivo de configuracion se puede pasar como argumento:
        //   java -cp build Main mi_config.properties
        // Si no, se busca "config.properties" en el directorio actual.
        // Si tampoco existe, se usan los valores por defecto (baseline clasico).
        String ruta = (args.length > 0) ? args[0] : "config.properties";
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
        System.out.println("Parametros:");
        System.out.print(cfg.resumen());
        System.out.println("---------------------------------");

        AlgoritmoGenetico ag = new AlgoritmoGenetico(catalogo, cfg);
        ag.getTiempos().sumar(Tiempos.Etapa.CARGA_DATOS, tCarga);

        long t0 = System.currentTimeMillis();
        Individuo mejor = ag.ejecutar();
        long tiempo = System.currentTimeMillis() - t0;

        System.out.println("---------------------------------");
        System.out.println("RESULTADO FINAL");
        System.out.println("Fitness          : " + mejor.getFitness());
        System.out.println("Intra (cohesion) : " + mejor.getIntra());
        System.out.println("Inter (diversidad): " + mejor.getInter());
        System.out.println("Tiempo total     : " + tiempo + " ms");
        System.out.println("---------------------------------");
        System.out.println("TIEMPO POR ETAPA");
        System.out.print(ag.getTiempos().reporte());
        System.out.println("---------------------------------");

        for (int i = 0; i < mejor.getKBundles(); i++) {
            Bundle b = mejor.getBundle(i);
            System.out.println("Bundle " + i + ": " + b.tamano()
                    + " canciones, duracion=" + b.getDuracionTotal() + " ms");
            for (Cancion c : b.getCanciones()) {
                System.out.println("    " + c.getTrackId()
                        + " | artista=" + c.getArtistaId()
                        + " | dur=" + c.getDuracion());
            }
        }

        verificarFactibilidad(mejor, catalogo, cfg);
    }

    /**
     * Verifica de forma independiente que la solucion cumple las restricciones del CRP.
     * Recalcula duraciones, artistas y repetidos desde las listas de canciones de cada
     * bundle (no usa los acumuladores internos de Bundle ni de Individuo).
     */
    static boolean verificarFactibilidad(Individuo ind, Catalogo cat, Config cfg) {
        return verificarFactibilidad(ind, cat, cfg, true);
    }

    /** Con detalle=false hace la misma verificacion sin imprimir nada (solo devuelve el veredicto). */
    static boolean verificarFactibilidad(Individuo ind, Catalogo cat, Config cfg, boolean detalle) {
        final PrintStream out = detalle ? System.out : new PrintStream(OutputStream.nullOutputStream());
        final long beta = cfg.presupuestoMax();
        final int minimo = Math.max(1, cfg.minCancionesBundle()); // nunca menos de 1: sin bundles vacios
        final long durMin = cfg.duracionMinBundle();
        final List<Bundle> bundles = ind.getBundles();
        boolean r1 =bundles.size() == cfg.kBundles();
        boolean r2 = true, r3 = true, r4 = true, r5 = true, r6 = true;
        Set<String> globales = new HashSet<>();

        out.println("=================================");
        out.println("VERIFICACION DE FACTIBILIDAD");
        out.println("k = " + cfg.kBundles() + " | beta = " + beta + " ms ("
                + (beta / 60000) + " min) por bundle | duracion minima = " + durMin + " ms ("
                + (durMin / 60000) + " min) | alfa = artistas unicos por bundle");
        out.println("=================================");

        for (int i = 0; i < bundles.size(); i++) {
            List<Cancion> cs = bundles.get(i).getCanciones();
            long dur = 0;
            Set<String> artistas = new HashSet<>();
            for (Cancion c : cs) {
                dur += c.getDuracion();
                if (!artistas.add(c.getArtistaId())) r4 = false;
                if (!globales.add(c.getTrackId())) r5 = false;
                if (cat.getCancionPorId(c.getTrackId()) == null) r6 = false;
            }
            if (cs.size() < minimo || dur < durMin) r2 = false;
            if (dur > beta) r3 = false;
            out.printf("Bundle %d: %2d canciones | duracion %d ms (%.2f min) | holgura %d ms | artistas distintos %d/%d%n",
                    i, cs.size(), dur, dur / 60000.0, beta - dur, artistas.size(), cs.size());
        }

        // Funcion objetivo recalculada desde cero (misma definicion que Individuo.evaluarFitness).
        double intra = 0, inter = 0;
        int paresIntra = 0, paresInter = 0;
        for (Bundle b : bundles) {
            List<Cancion> cs = b.getCanciones();
            for (int i = 0; i < cs.size(); i++) {
                for (int j = i + 1; j < cs.size(); j++) {
                    intra += cs.get(i).getSimilitud(cs.get(j).getTrackId());
                    paresIntra++;
                }
            }
        }
        for (int a = 0; a < bundles.size(); a++) {
            for (int b = a + 1; b < bundles.size(); b++) {
                double max = 0;
                for (Cancion ca : bundles.get(a).getCanciones()) {
                    for (Cancion cb : bundles.get(b).getCanciones()) {
                        max = Math.max(max, ca.getSimilitud(cb.getTrackId()));
                    }
                }
                inter += 1.0 - max;
                paresInter++;
            }
        }
        if (cfg.normalizar()) {
            intra = paresIntra == 0 ? 0 : intra / paresIntra;
            inter = paresInter == 0 ? 0 : inter / paresInter;
        }
        double fitness = cfg.gamma() * intra + (1.0 - cfg.gamma()) * inter;
        boolean r7 = cerca(intra, ind.getIntra()) && cerca(inter, ind.getInter())
                && cerca(fitness, ind.getFitness());

        out.println("---------------------------------");
        out.println(marca(r1) + "R1 numero de bundles = " + bundles.size() + " (esperado " + cfg.kBundles() + ")");
        out.println(marca(r2) + "R2 cada bundle tiene al menos " + minimo + " cancion(es) y dura al menos "
                + (durMin / 60000.0) + " min");
        out.println(marca(r3) + "R3 presupuesto: duracion de cada bundle <= beta");
        out.println(marca(r4) + "R4 alfa: ningun artista repetido dentro de un bundle");
        out.println(marca(r5) + "R5 ninguna cancion repetida (ni dentro de un bundle ni entre bundles)");
        out.println(marca(r6) + "R6 todas las canciones pertenecen al catalogo");
        out.println(marca(r7) + "R7 funcion objetivo recalculada coincide con la del AG");
        out.printf("   recalculado: intra=%.4f | inter=%.4f | fitness=%.4f%n", intra, inter, fitness);
        out.printf("   del AG     : intra=%.4f | inter=%.4f | fitness=%.4f%n",
                ind.getIntra(), ind.getInter(), ind.getFitness());
        out.println("---------------------------------");

        boolean ok = r1 && r2 && r3 && r4 && r5 && r6 && r7;
        out.println(ok ? "RESULTADO: SOLUCION FACTIBLE (cumple todas las restricciones)"
                              : "RESULTADO: SOLUCION NO FACTIBLE (revisar las lineas [FALLA])");
        return ok;
    }

    private static String marca(boolean cumple) {
        return cumple ? "[OK]    " : "[FALLA] ";
    }

    private static boolean cerca(double a, double b) {
        return Math.abs(a - b) <= 1e-3 * Math.max(1.0, Math.abs(a));
    }
}
