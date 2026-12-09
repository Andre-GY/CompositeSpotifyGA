import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Optimizador dedicado de MAXIMO INTRA (cohesion), para explorar cuanto se puede
 * subir el intra con operadores problem-aware. NO toca el AG mono ni el NSGA-II:
 * es un heuristico standalone (construccion + busqueda local) que solo reusa
 * Individuo/Bundle/Cancion/Catalogo/Config.
 *
 * Idea (dos palancas combinadas):
 *  1) CARDINALIDAD: intra es una SUMA de similitudes de pares >= 0, asi que
 *     agregar cualquier cancion nunca baja el intra, y el numero de pares crece
 *     cuadraticamente con las canciones del bundle. Conviene EMPACAR al maximo,
 *     prefiriendo canciones CORTAS (caben mas).
 *  2) VECINDARIO (calidad): elegir canciones SIMILARES a las que ya estan en el
 *     bundle. Como el catalogo es chico (500), en vez de muestrear 5-20 al azar
 *     (la debilidad de los operadores del GA) se ESCANEAN TODOS los candidatos
 *     factibles y se elige el mejor real.
 *
 * Ambas palancas se unifican en una sola regla de densidad al construir:
 *     densidad(c) = (similitud aportada al bundle + EPS) / duracion(c)
 * El numerador premia lo similar; dividir por la duracion premia lo corto (mas
 * canciones por presupuesto). Con similitud alta manda la calidad; cuando ya no
 * quedan similares, EPS/duracion favorece a las mas cortas (maximiza cantidad).
 *
 * Uso:  java -cp build MaxIntra [config_max_intra.properties]
 */
public class MaxIntra {

    // Peso base que garantiza el llenado por cardinalidad cuando la similitud se
    // agota (pequeno frente a las similitudes tipicas de un par afin).
    private static final float EPS = 0.01f;
    private static final int MAX_PASES_LS = 30;

    public static void main(String[] args) throws IOException {
        String ruta = (args.length > 0) ? args[0] : "config_max_intra.properties";
        Config cfg;
        if (new File(ruta).exists()) {
            cfg = new Config(ruta);
            System.out.println("Configuracion cargada de: " + ruta);
        } else {
            cfg = new Config();
            System.out.println("Sin archivo de configuracion; usando valores por defecto.");
        }

        int corridas = cfg.getInt("exp.corridas", 30);
        String dir = cfg.getStr("exp.dir", "resultados/max_intra");
        Files.createDirectories(Paths.get(dir));

        System.out.println("Cargando catalogo...");
        Catalogo catalogo = new Catalogo();
        catalogo.setRandom(cfg.rnd());
        catalogo.cargar(cfg.dataDir());
        System.out.println("Catalogo cargado: " + catalogo.tamano() + " canciones\n");
        Random rnd = cfg.rnd();

        System.out.println("=========================================");
        System.out.println("MAXIMIZAR INTRA (construccion + busqueda local)");
        System.out.println("kBundles=" + cfg.kBundles() + " presupuesto=" + cfg.presupuestoMax()
                + " corridas=" + corridas);
        System.out.println("=========================================");

        List<Float> intras = new ArrayList<>();
        Individuo mejorGlobal = null;

        try (BufferedWriter w = new BufferedWriter(new FileWriter(dir + "/max_intra.csv"))) {
            w.write("run,intra,inter,total_canciones,time_ms\n");
            for (int run = 1; run <= corridas; run++) {
                long t0 = System.currentTimeMillis();
                Individuo ind = construir(cfg, catalogo, rnd);
                mejorar(cfg, catalogo, ind);
                ind.evaluarFitness();
                long t = System.currentTimeMillis() - t0;

                int total = totalCanciones(ind);
                intras.add(ind.getIntra());
                w.write(run + "," + ind.getIntra() + "," + ind.getInter() + "," + total + "," + t + "\n");
                System.out.println("Run " + run + "/" + corridas + " - intra=" + ind.getIntra()
                        + " | inter=" + ind.getInter() + " | canciones=" + total + " | " + t + " ms");

                if (mejorGlobal == null || ind.getIntra() > mejorGlobal.getIntra()) {
                    mejorGlobal = ind;
                }
            }
        }

        // Resumen.
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE, suma = 0f;
        for (float v : intras) { min = Math.min(min, v); max = Math.max(max, v); suma += v; }
        float media = suma / intras.size();
        List<Float> orden = new ArrayList<>(intras);
        orden.sort(null);
        float mediana = orden.get(orden.size() / 2);

        System.out.println("\n=========================================");
        System.out.println("RESUMEN INTRA -> min=" + min + " | media=" + media
                + " | mediana=" + mediana + " | MAX=" + max);
        System.out.println("(referencia: el mejor GA mono-objetivo daba intra ~74-77)");
        System.out.println("=========================================");
        System.out.println("Mejor solucion (intra=" + mejorGlobal.getIntra()
                + ", inter=" + mejorGlobal.getInter() + ", canciones=" + totalCanciones(mejorGlobal) + "):");
        for (int i = 0; i < mejorGlobal.getKBundles(); i++) {
            Bundle b = mejorGlobal.getBundle(i);
            System.out.println("  Bundle " + i + ": " + b.tamano() + " canciones, "
                    + b.getDuracionTotal() + " ms");
        }
        System.out.println("CSV: " + dir + "/max_intra.csv");
    }

    // ------------------------------------------------------------------
    // Construccion: greedy por densidad (similitud aportada + EPS)/duracion.
    // ------------------------------------------------------------------
    private static Individuo construir(Config cfg, Catalogo cat, Random rnd) {
        int k = cfg.kBundles();
        Individuo ind = new Individuo(k, cfg.presupuestoMax(), 1f, false);
        List<Cancion> todas = cat.getCanciones();

        for (int i = 0; i < k; i++) {
            Bundle b = ind.getBundle(i);

            // Semilla: entre varios candidatos al azar, elegir el de MEJOR vecino
            // disponible (nucleo afin fuerte). Mantiene variedad entre corridas pero
            // reduce la varianza de sembrar una cancion "aislada" sin vecinos buenos.
            Cancion seed = null;
            float mejorVecino = -1f;
            for (int intento = 0; intento < 15; intento++) {
                Cancion s = todas.get(rnd.nextInt(todas.size()));
                if (ind.contieneTrackGlobal(s.getTrackId())) continue;
                if (!b.cabe(s)) continue;
                float mv = mejorSimDisponible(ind, s, todas);
                if (mv > mejorVecino) { mejorVecino = mv; seed = s; }
            }
            if (seed != null) ind.agregar(i, seed);

            // Greedy por densidad hasta que no quepa nada mas.
            while (true) {
                Cancion mejor = mejorPorDensidad(ind, b, todas);
                if (mejor == null) break;
                ind.agregar(i, mejor);
            }
        }
        ind.evaluarFitness();
        return ind;
    }

    /** Mejor candidato factible por densidad (similitud aportada + EPS)/duracion. */
    private static Cancion mejorPorDensidad(Individuo ind, Bundle b, List<Cancion> todas) {
        Cancion mejor = null;
        float mejorDens = -1f;
        for (Cancion c : todas) {
            if (ind.contieneTrackGlobal(c.getTrackId())) continue;
            if (b.contieneArtista(c.getArtistaId())) continue;
            if (!b.cabe(c)) continue;
            float contrib = aporte(c, b);
            float dens = (contrib + EPS) / c.getDuracion();
            if (dens > mejorDens) {
                mejorDens = dens;
                mejor = c;
            }
        }
        return mejor;
    }

    // ------------------------------------------------------------------
    // Busqueda local: pasadas de reemplazo, split y relleno hasta estabilizar.
    // ------------------------------------------------------------------
    private static void mejorar(Config cfg, Catalogo cat, Individuo ind) {
        List<Cancion> todas = cat.getCanciones();
        boolean mejoro = true;
        int pases = 0;
        while (mejoro && pases < MAX_PASES_LS) {
            mejoro = false;
            pases++;
            for (int i = 0; i < ind.getKBundles(); i++) {
                if (pasoReemplazo(ind, i, todas)) mejoro = true;
                if (pasoSplit(ind, i, todas)) mejoro = true;
                if (pasoRelleno(ind, i, todas)) mejoro = true;
            }
            // Movidas inter-bundle: mover cada cancion a su mejor cluster (swap).
            if (pasoSwapEntreBundles(ind)) mejoro = true;
        }
        ind.evaluarFitness();
    }

    /**
     * Swap entre bundles: por cada par de bundles y cada cancion s de uno, busca
     * la cancion t del otro cuyo intercambio (s<->t) mas aumente el intra total.
     * Preserva la cardinalidad de ambos bundles y respeta beta/alfa. El delta se
     * calcula analiticamente (sin re-evaluar todo) para que sea barato:
     *   delta = aporte(t->i sin s) + aporte(s->j sin t) - aporte(s en i) - aporte(t en j)
     */
    private static boolean pasoSwapEntreBundles(Individuo ind) {
        boolean mejoro = false;
        int k = ind.getKBundles();
        int budget = ind.getPresupuestoMax();
        for (int i = 0; i < k; i++) {
            Bundle bi = ind.getBundle(i);
            for (int j = i + 1; j < k; j++) {
                Bundle bj = ind.getBundle(j);
                List<Cancion> copiaI = new ArrayList<>(bi.getCanciones());
                for (Cancion s : copiaI) {
                    if (bi.getCanciones().indexOf(s) < 0) continue; // ya movida
                    float aporteSi = aporteExcluyendo(s, bi);
                    Cancion mejorT = null;
                    float mejorDelta = 1e-4f;
                    for (Cancion t : bj.getCanciones()) {
                        if (bj.getDuracionTotal() - t.getDuracion() + s.getDuracion() > budget) continue;
                        if (bi.getDuracionTotal() - s.getDuracion() + t.getDuracion() > budget) continue;
                        if (artistaEnBundleExcepto(bj, s.getArtistaId(), t)) continue;
                        if (artistaEnBundleExcepto(bi, t.getArtistaId(), s)) continue;
                        float delta = aporteHacia(t, bi, s) + aporteHacia(s, bj, t)
                                - aporteSi - aporteExcluyendo(t, bj);
                        if (delta > mejorDelta) { mejorDelta = delta; mejorT = t; }
                    }
                    if (mejorT != null) {
                        int idxS = bi.getCanciones().indexOf(s);
                        int idxT = bj.getCanciones().indexOf(mejorT);
                        ind.eliminarPorIndice(i, idxS);
                        ind.eliminarPorIndice(j, idxT);
                        ind.agregar(i, mejorT);
                        ind.agregar(j, s);
                        mejoro = true;
                    }
                }
            }
        }
        if (mejoro) ind.evaluarFitness();
        return mejoro;
    }

    /** Reemplaza cada cancion por otra factible con mayor aporte (misma cardinalidad). */
    private static boolean pasoReemplazo(Individuo ind, int i, List<Cancion> todas) {
        Bundle b = ind.getBundle(i);
        boolean mejoro = false;
        List<Cancion> snapshot = new ArrayList<>(b.getCanciones());
        for (Cancion actual : snapshot) {
            int idx = b.getCanciones().indexOf(actual);
            if (idx < 0) continue;
            float aporteActual = aporteExcluyendo(actual, b);
            Cancion rem = ind.eliminarPorIndice(i, idx);
            if (rem == null) continue;

            Cancion mejor = null;
            float mejorAporte = aporteActual; // solo aceptar si supera al actual
            for (Cancion c : todas) {
                if (ind.contieneTrackGlobal(c.getTrackId())) continue;
                if (b.contieneArtista(c.getArtistaId())) continue;
                if (!b.cabe(c)) continue;
                float a = aporte(c, b);
                if (a > mejorAporte) {
                    mejorAporte = a;
                    mejor = c;
                }
            }
            if (mejor != null) {
                ind.agregar(i, mejor);
                mejoro = true;
            } else {
                ind.agregar(i, rem); // restaurar
            }
        }
        return mejoro;
    }

    /**
     * Split: quita una cancion y agrega DOS mas cortas factibles que quepan en el
     * presupuesto liberado. Sube la cardinalidad (+1 cancion). Acepta si el intra
     * del bundle no baja (mide aporte de las 2 nuevas vs la quitada).
     */
    private static boolean pasoSplit(Individuo ind, int i, List<Cancion> todas) {
        Bundle b = ind.getBundle(i);
        boolean mejoro = false;
        List<Cancion> snapshot = new ArrayList<>(b.getCanciones());
        for (Cancion actual : snapshot) {
            int idx = b.getCanciones().indexOf(actual);
            if (idx < 0) continue;
            float aporteActual = aporteExcluyendo(actual, b);
            Cancion rem = ind.eliminarPorIndice(i, idx);
            if (rem == null) continue;

            // Primera de las dos nuevas (mayor aporte factible).
            Cancion c1 = mejorAporteFactible(ind, b, todas);
            if (c1 == null) { ind.agregar(i, rem); continue; }
            float aporteC1 = aporte(c1, b);
            ind.agregar(i, c1);

            // Segunda (mayor aporte factible, ya con c1 dentro).
            Cancion c2 = mejorAporteFactible(ind, b, todas);
            float ganancia = aporteC1;
            if (c2 != null) {
                ganancia += aporte(c2, b);
                ind.agregar(i, c2);
            }

            if (ganancia >= aporteActual && c2 != null) {
                // +1 cancion y no bajo el intra del bundle: aceptar.
                mejoro = true;
            } else {
                // Revertir al estado original.
                quitarCancion(ind, i, c1);
                if (c2 != null) quitarCancion(ind, i, c2);
                ind.agregar(i, rem);
            }
        }
        return mejoro;
    }

    /** Relleno: agrega la mejor cancion factible mientras quede presupuesto (monotono). */
    private static boolean pasoRelleno(Individuo ind, int i, List<Cancion> todas) {
        Bundle b = ind.getBundle(i);
        boolean mejoro = false;
        while (true) {
            Cancion mejor = mejorPorDensidad(ind, b, todas);
            if (mejor == null) break;
            ind.agregar(i, mejor);
            mejoro = true;
        }
        return mejoro;
    }

    /** Mejor candidato factible por aporte de similitud (sin dividir por duracion). */
    private static Cancion mejorAporteFactible(Individuo ind, Bundle b, List<Cancion> todas) {
        Cancion mejor = null;
        float mejorAporte = -1f;
        for (Cancion c : todas) {
            if (ind.contieneTrackGlobal(c.getTrackId())) continue;
            if (b.contieneArtista(c.getArtistaId())) continue;
            if (!b.cabe(c)) continue;
            float a = aporte(c, b);
            if (a > mejorAporte) {
                mejorAporte = a;
                mejor = c;
            }
        }
        return mejor;
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------
    private static float aporte(Cancion c, Bundle b) {
        float s = 0f;
        for (Cancion x : b.getCanciones()) s += c.getSimilitud(x.getTrackId());
        return s;
    }

    private static float aporteExcluyendo(Cancion c, Bundle b) {
        float s = 0f;
        for (Cancion x : b.getCanciones()) {
            if (x == c) continue;
            s += c.getSimilitud(x.getTrackId());
        }
        return s;
    }

    /** Suma de similitudes de c hacia las canciones de b, salvo 'excepto'. */
    private static float aporteHacia(Cancion c, Bundle b, Cancion excepto) {
        float s = 0f;
        for (Cancion x : b.getCanciones()) {
            if (x == excepto) continue;
            s += c.getSimilitud(x.getTrackId());
        }
        return s;
    }

    /** Mejor similitud de s con una cancion aun no usada (para elegir semilla). */
    private static float mejorSimDisponible(Individuo ind, Cancion s, List<Cancion> todas) {
        float mx = -1f;
        for (Cancion c : todas) {
            if (c == s) continue;
            if (ind.contieneTrackGlobal(c.getTrackId())) continue;
            float sim = s.getSimilitud(c.getTrackId());
            if (sim > mx) mx = sim;
        }
        return mx;
    }

    /** True si el bundle contiene el artista, ignorando la cancion 'excepto'. */
    private static boolean artistaEnBundleExcepto(Bundle b, String artista, Cancion excepto) {
        for (Cancion y : b.getCanciones()) {
            if (y == excepto) continue;
            if (y.getArtistaId().equals(artista)) return true;
        }
        return false;
    }

    private static void quitarCancion(Individuo ind, int i, Cancion c) {
        int idx = ind.getBundle(i).getCanciones().indexOf(c);
        if (idx >= 0) ind.eliminarPorIndice(i, idx);
    }

    private static int totalCanciones(Individuo ind) {
        int t = 0;
        for (int i = 0; i < ind.getKBundles(); i++) t += ind.getBundle(i).tamano();
        return t;
    }
}
