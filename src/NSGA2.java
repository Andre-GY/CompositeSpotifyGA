import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * NSGA-II (Deb et al. 2002) para el Composite Retrieval Problem.
 *
 * Version multiobjetivo del AG: en vez de escalarizar con gamma, optimiza los
 * dos objetivos por separado, intra (cohesion) e inter (diversidad entre
 * bundles), AMBOS a maximizar, y devuelve un frente de Pareto de soluciones no
 * dominadas.
 *
 * Reutiliza intacta la infraestructura del AG mono-objetivo: la representacion
 * ({@link Individuo}, {@link Bundle}), la inicializacion (greedy/aleatoria) y los
 * operadores de {@link Cruzamiento} y {@link Mutacion}. Lo especifico de NSGA-II
 * (dominancia, non-dominated sort, crowding distance, seleccion aglomerada) vive
 * en {@link FrenteNoDominado} y {@link SeleccionNSGA2}.
 *
 * Ciclo por generacion (elitista mu+lambda):
 *   1. Generar descendencia Q (tamano N) por torneo aglomerado + cruzamiento + mutacion.
 *   2. Unir R = P union Q (2N) y ordenarlo en frentes por dominancia.
 *   3. Llenar la nueva P frente por frente; el frente que desborda se trunca
 *      tomando los de mayor crowding distance.
 */
public class NSGA2 {

    private final Catalogo catalogo;
    private final Config cfg;
    private final Random rnd;
    private final double refIntra;
    private final double refInter;

    private List<Individuo> poblacion;
    private boolean verbose = true;
    private boolean grabarHistoria = false;
    private double[] historiaHV;
    private final Tiempos tiempos = new Tiempos();

    public NSGA2(Catalogo catalogo, Config cfg) {
        this.catalogo = catalogo;
        this.cfg = cfg;
        this.rnd = cfg.rnd();
        this.refIntra = cfg.getDouble("hv.refIntra", 0.0);
        this.refInter = cfg.getDouble("hv.refInter", 0.0);
    }

    public void setVerbose(boolean verbose) { this.verbose = verbose; }
    public void setGrabarHistoria(boolean grabar) { this.grabarHistoria = grabar; }
    public double[] getHistoriaHV() { return historiaHV; }
    public List<Individuo> getPoblacionFinal() { return poblacion; }
    /** Tiempo acumulado por etapa de la ultima ejecucion (timers pedidos el 2026-10-23). */
    public Tiempos getTiempos() { return tiempos; }

    /** Ejecuta NSGA-II y devuelve el frente de Pareto final (soluciones de rank 0). */
    public List<Individuo> ejecutar() {
        int n = cfg.poblacion();
        int gens = cfg.generaciones();

        inicializarPoblacion(n);
        long t = System.nanoTime();
        List<List<Individuo>> frentes = FrenteNoDominado.fastNonDominatedSort(poblacion);
        for (List<Individuo> f : frentes) FrenteNoDominado.asignarCrowdingDistance(f);
        t = tiempos.sumar(Tiempos.Etapa.REEMPLAZO, t);

        if (grabarHistoria) {
            historiaHV = new double[gens + 1];
            historiaHV[0] = Metricas.hypervolume2D(frentes.get(0), refIntra, refInter);
        }
        if (verbose) {
            double hv = Metricas.hypervolume2D(frentes.get(0), refIntra, refInter);
            System.out.println("Generacion 0 - |F0|=" + frentes.get(0).size() + " HV=" + hv);
        }
        tiempos.sumar(Tiempos.Etapa.METRICAS, t);

        for (int gen = 1; gen <= gens; gen++) {
            List<Individuo> hijos = generarDescendencia(n);

            t = System.nanoTime();
            List<Individuo> union = new ArrayList<>(2 * n);
            union.addAll(poblacion);
            union.addAll(hijos);

            frentes = FrenteNoDominado.fastNonDominatedSort(union);
            List<Individuo> nueva = new ArrayList<>(n);
            int i = 0;
            while (i < frentes.size() && nueva.size() + frentes.get(i).size() <= n) {
                FrenteNoDominado.asignarCrowdingDistance(frentes.get(i));
                nueva.addAll(frentes.get(i));
                i++;
            }
            // El frente que desborda se trunca por crowding distance (mayor primero).
            if (nueva.size() < n && i < frentes.size()) {
                List<Individuo> ultimo = frentes.get(i);
                FrenteNoDominado.asignarCrowdingDistance(ultimo);
                ultimo.sort((a, b) -> Double.compare(b.getCrowdingDistance(), a.getCrowdingDistance()));
                int faltan = n - nueva.size();
                for (int j = 0; j < faltan; j++) nueva.add(ultimo.get(j));
            }
            poblacion = nueva;
            t = tiempos.sumar(Tiempos.Etapa.REEMPLAZO, t);

            if (grabarHistoria || verbose) {
                List<Individuo> f0 = filtrarRank0(poblacion);
                double hv = Metricas.hypervolume2D(f0, refIntra, refInter);
                if (grabarHistoria) historiaHV[gen] = hv;
                if (verbose && gen % 50 == 0) {
                    System.out.println("Generacion " + gen + " - |F0|=" + f0.size() + " HV=" + hv);
                }
            }
            tiempos.sumar(Tiempos.Etapa.METRICAS, t);
        }
        return filtrarRank0(poblacion);
    }

    // ------------------------------------------------------------------
    // Inicializacion (misma logica que el AG mono-objetivo)
    // ------------------------------------------------------------------
    private void inicializarPoblacion(int n) {
        poblacion = new ArrayList<>(n);
        String modo = cfg.inicializacion();
        int numDensidad = 0, numGreedy = 0;
        switch (modo) {
            case "densidad":        numDensidad = n; break;
            case "densidadHibrida": numDensidad = (int) (n * cfg.greedyPorcentaje()); break;
            case "greedy":          numGreedy = n; break;
            case "hibrida":         numGreedy = (int) (n * cfg.greedyPorcentaje()); break;
            default:                break; // aleatoria
        }
        for (int i = 0; i < n; i++) {
            long t = System.nanoTime();
            Individuo ind = nuevoIndividuo();
            if (i < numDensidad) {
                ind.inicializarDensidad(catalogo);
            } else if (i < numDensidad + numGreedy) {
                ind.inicializarGreedy(catalogo);
            } else {
                ind.inicializarAleatorio(catalogo);
            }
            t = tiempos.sumar(Tiempos.Etapa.INICIALIZACION, t);
            cfg.reparar(ind, catalogo, rnd);
            t = tiempos.sumar(Tiempos.Etapa.REPARACION, t);
            ind.evaluarFitness(); // pobla intra e inter (los objetivos)
            tiempos.sumar(Tiempos.Etapa.EVALUACION, t);
            poblacion.add(ind);
        }
    }

    // ------------------------------------------------------------------
    // Descendencia: seleccion aglomerada + cruzamiento + mutacion (reusados)
    // ------------------------------------------------------------------
    private List<Individuo> generarDescendencia(int n) {
        List<Individuo> hijos = new ArrayList<>(n);
        while (hijos.size() < n) {
            long t = System.nanoTime();
            Individuo p1 = SeleccionNSGA2.seleccionar(poblacion, rnd);
            Individuo p2 = SeleccionNSGA2.seleccionar(poblacion, rnd);
            t = tiempos.sumar(Tiempos.Etapa.SELECCION, t);

            Individuo h1, h2;
            if (rnd.nextDouble() < cfg.probCruzamiento()) {
                Individuo[] hh = Cruzamiento.cruzar(p1, p2, cfg, rnd);
                h1 = hh[0];
                h2 = hh[1];
            } else {
                h1 = copiar(p1);
                h2 = copiar(p2);
            }
            tiempos.sumar(Tiempos.Etapa.CRUZAMIENTO, t);

            mutarYMejorar(h1);
            hijos.add(h1);

            if (hijos.size() < n) {
                mutarYMejorar(h2);
                hijos.add(h2);
            }
        }
        return hijos;
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------
    private void mutar(Individuo hijo) {
        if (cfg.mutacion().equals("porItem")) {
            // La probabilidad se evalua item por item dentro del operador.
            Mutacion.aplicar(hijo, catalogo, cfg, rnd);
        } else if (rnd.nextDouble() < cfg.probMutacion()) {
            // Operadores memeticos: probabilidad por hijo.
            Mutacion.aplicar(hijo, catalogo, cfg, rnd);
        }
    }

    /**
     * Mutacion + reparacion + evaluacion + busqueda local (si esta activa).
     * La reparacion ({@link Individuo#reparar}) va despues de cada operador que cambia
     * canciones: el cruzamiento puede dejar bundles vacios (y inter premia los bundles
     * vacios, 1 - 0 por cada par) y la mutacion y la busqueda local intercambian
     * canciones de distinta duracion, asi que un bundle puede quedar bajo los 50 min.
     */
    private void mutarYMejorar(Individuo hijo) {
        long t = System.nanoTime();
        mutar(hijo);
        t = tiempos.sumar(Tiempos.Etapa.MUTACION, t);
        cfg.reparar(hijo, catalogo, rnd);
        t = tiempos.sumar(Tiempos.Etapa.REPARACION, t);
        hijo.evaluarFitness();
        t = tiempos.sumar(Tiempos.Etapa.EVALUACION, t);
        if (cfg.busquedaLocal()) {
            BusquedaLocal.hillClimbingDominancia(hijo, catalogo, cfg.iteracionesBL(), rnd);
            t = tiempos.sumar(Tiempos.Etapa.BUSQUEDA_LOCAL, t);
            if (cfg.reparar(hijo, catalogo, rnd)) hijo.evaluarFitness();
            tiempos.sumar(Tiempos.Etapa.REPARACION, t);
        }
    }

    private Individuo nuevoIndividuo() {
        return new Individuo(cfg.kBundles(), cfg.presupuestoMax(), cfg.gamma(), cfg.normalizar());
    }

    private Individuo copiar(Individuo origen) {
        Individuo copia = new Individuo(origen.getKBundles(), origen.getPresupuestoMax(),
                origen.getGamma(), origen.isNormalizar());
        for (int i = 0; i < origen.getKBundles(); i++) {
            for (Cancion c : origen.getBundle(i).getCanciones()) {
                copia.agregar(i, c);
            }
        }
        copia.evaluarFitness();
        return copia;
    }

    private static List<Individuo> filtrarRank0(List<Individuo> pop) {
        List<Individuo> f = new ArrayList<>();
        for (Individuo ind : pop) {
            if (ind.getRank() == 0) f.add(ind);
        }
        return f;
    }
}
