import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Algoritmo genetico parametrizable para el Composite Retrieval Problem.
 *
 * Todo el comportamiento (inicializacion, seleccion, cruzamiento, mutacion,
 * estrategia de reemplazo, busqueda local) se controla desde {@link Config},
 * que se lee de un archivo .properties. Asi se pueden lanzar experimentos
 * cambiando un valor del archivo, sin tocar el codigo.
 *
 * Dos estrategias de evolucion:
 *  - generacional (BASELINE): en cada generacion se construye una poblacion nueva
 *    completa via seleccion -> cruzamiento -> mutacion, con elitismo opcional.
 *  - estacionario (extension): steady-state, 2 hijos por generacion que reemplazan
 *    por crowding o al peor. Aqui encajan las extensiones memeticas.
 */
public class AlgoritmoGenetico {

    private final Catalogo catalogo;
    private final Config cfg;
    private final Random rnd;

    private List<Individuo> poblacion;
    private boolean verbose = true;
    private boolean grabarHistoria = false;
    private float[] historiaMejorFitness;
    private final Tiempos tiempos = new Tiempos();

    public AlgoritmoGenetico(Catalogo catalogo, Config cfg) {
        this.catalogo = catalogo;
        this.cfg = cfg;
        this.rnd = cfg.rnd();
    }

    public void setVerbose(boolean verbose) {
        this.verbose = verbose;
    }

    public void setGrabarHistoria(boolean grabar) {
        this.grabarHistoria = grabar;
    }

    public float[] getHistoriaMejorFitness() {
        return historiaMejorFitness;
    }

    /** Tiempo acumulado por etapa de la ultima ejecucion (timers pedidos el 2026-10-23). */
    public Tiempos getTiempos() {
        return tiempos;
    }

    public Individuo ejecutar() {
        inicializarPoblacion();
        int numGeneraciones = cfg.generaciones();
        if (grabarHistoria) {
            historiaMejorFitness = new float[numGeneraciones + 1];
            historiaMejorFitness[0] = mejor().getFitness();
        }
        if (verbose) {
            System.out.println("Generacion 0 - Mejor fitness: " + mejor().getFitness());
        }

        boolean estacionario = cfg.estrategia().equals("estacionario");
        for (int gen = 1; gen <= numGeneraciones; gen++) {
            if (estacionario) {
                pasoEstacionario();
            } else {
                pasoGeneracional();
            }
            long t = System.nanoTime();
            if (grabarHistoria) {
                historiaMejorFitness[gen] = mejor().getFitness();
            }
            if (verbose && gen % 10 == 0) {
                System.out.println("Generacion " + gen + " - Mejor fitness: " + mejor().getFitness());
            }
            tiempos.sumar(Tiempos.Etapa.METRICAS, t);
        }
        return mejor();
    }

    // ------------------------------------------------------------------
    // Inicializacion
    // ------------------------------------------------------------------
    private void inicializarPoblacion() {
        int n = cfg.poblacion();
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
            ind.evaluarFitness();
            tiempos.sumar(Tiempos.Etapa.EVALUACION, t);
            poblacion.add(ind);
        }
    }

    // ------------------------------------------------------------------
    // Estrategia generacional (baseline clasico)
    // ------------------------------------------------------------------
    private void pasoGeneracional() {
        int n = cfg.poblacion();
        List<Individuo> nueva = new ArrayList<>(n);

        long t = System.nanoTime();
        if (cfg.elitismo()) {
            nueva.add(copiar(mejor())); // se conserva el mejor
        }
        tiempos.sumar(Tiempos.Etapa.REEMPLAZO, t);

        while (nueva.size() < n) {
            t = System.nanoTime();
            Individuo p1 = Seleccion.seleccionar(poblacion, cfg, rnd);
            Individuo p2 = Seleccion.seleccionar(poblacion, cfg, rnd);
            t = tiempos.sumar(Tiempos.Etapa.SELECCION, t);

            Individuo h1, h2;
            if (rnd.nextDouble() < cfg.probCruzamiento()) {
                Individuo[] hijos = Cruzamiento.cruzar(p1, p2, cfg, rnd);
                h1 = hijos[0];
                h2 = hijos[1];
            } else {
                h1 = copiar(p1);
                h2 = copiar(p2);
            }
            tiempos.sumar(Tiempos.Etapa.CRUZAMIENTO, t);

            procesarHijo(h1, nueva);
            procesarHijo(h2, nueva);
        }
        poblacion = nueva;
    }

    private void procesarHijo(Individuo hijo, List<Individuo> nueva) {
        if (nueva.size() >= cfg.poblacion()) return;
        mutarYMejorar(hijo);
        nueva.add(hijo);
    }

    /**
     * Mutacion + reparacion + evaluacion + busqueda local (si esta activa).
     * Se repara despues de cada operador que cambia canciones, para que el hijo
     * cumpla los minimos por bundle (duracionMinBundle, minCancionesBundle).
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
            BusquedaLocal.hillClimbing(hijo, catalogo, cfg.iteracionesBL(), rnd);
            t = tiempos.sumar(Tiempos.Etapa.BUSQUEDA_LOCAL, t);
            if (cfg.reparar(hijo, catalogo, rnd)) hijo.evaluarFitness();
            tiempos.sumar(Tiempos.Etapa.REPARACION, t);
        }
    }

    // ------------------------------------------------------------------
    // Estrategia estacionaria (steady-state, extensiones memeticas)
    // ------------------------------------------------------------------
    private void pasoEstacionario() {
        long t = System.nanoTime();
        Individuo p1 = Seleccion.seleccionar(poblacion, cfg, rnd);
        Individuo p2 = Seleccion.seleccionar(poblacion, cfg, rnd);
        t = tiempos.sumar(Tiempos.Etapa.SELECCION, t);

        Individuo h1, h2;
        if (rnd.nextDouble() < cfg.probCruzamiento()) {
            Individuo[] hijos = Cruzamiento.cruzar(p1, p2, cfg, rnd);
            h1 = hijos[0];
            h2 = hijos[1];
        } else {
            h1 = copiar(p1);
            h2 = copiar(p2);
        }
        tiempos.sumar(Tiempos.Etapa.CRUZAMIENTO, t);

        mutarYMejorar(h1);
        mutarYMejorar(h2);

        t = System.nanoTime();
        insertarEstacionario(h1);
        insertarEstacionario(h2);
        tiempos.sumar(Tiempos.Etapa.REEMPLAZO, t);
    }

    private void insertarEstacionario(Individuo hijo) {
        if (cfg.reemplazo().equals("peor")) {
            reemplazarPeor(hijo);
        } else {
            reemplazarPorCrowding(hijo, cfg.crowdingFactor());
        }
    }

    private void reemplazarPeor(Individuo hijo) {
        int idxPeor = 0;
        for (int i = 1; i < poblacion.size(); i++) {
            if (poblacion.get(i).getFitness() < poblacion.get(idxPeor).getFitness()) {
                idxPeor = i;
            }
        }
        if (hijo.getFitness() > poblacion.get(idxPeor).getFitness()) {
            poblacion.set(idxPeor, hijo);
        }
    }

    private void reemplazarPorCrowding(Individuo hijo, int crowdingFactor) {
        int idxMasSimilar = rnd.nextInt(poblacion.size());
        float menorDistancia = distanciaJaccard(hijo, poblacion.get(idxMasSimilar));

        for (int k = 1; k < crowdingFactor; k++) {
            int idx = rnd.nextInt(poblacion.size());
            float dist = distanciaJaccard(hijo, poblacion.get(idx));
            if (dist < menorDistancia) {
                menorDistancia = dist;
                idxMasSimilar = idx;
            }
        }

        if (hijo.getFitness() > poblacion.get(idxMasSimilar).getFitness()) {
            poblacion.set(idxMasSimilar, hijo);
        }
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

    private Individuo nuevoIndividuo() {
        return new Individuo(cfg.kBundles(), cfg.presupuestoMax(), cfg.gamma(), cfg.normalizar());
    }

    private float distanciaJaccard(Individuo a, Individuo b) {
        Set<String> tracksA = a.getTrackIdsGlobales();
        Set<String> tracksB = b.getTrackIdsGlobales();
        int interseccion = 0;
        for (String t : tracksA) {
            if (tracksB.contains(t)) interseccion++;
        }
        int union = tracksA.size() + tracksB.size() - interseccion;
        return union == 0 ? 0f : 1f - (float) interseccion / union;
    }

    /**
     * Diversidad de la poblacion actual (tras ejecutar(), es la poblacion final):
     * promedio de la distancia de Jaccard entre TODOS los pares de individuos.
     * 0 = poblacion colapsada (todos iguales, sin diversidad); cercano a 1 =
     * soluciones muy distintas entre si. Mide que tan variadas son las soluciones
     * completas, no la diversidad interna (inter) de un individuo.
     */
    public float diversidadPoblacion() {
        int n = poblacion.size();
        if (n < 2) return 0f;
        double suma = 0;
        int pares = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                suma += distanciaJaccard(poblacion.get(i), poblacion.get(j));
                pares++;
            }
        }
        return (float) (suma / pares);
    }

    private Individuo mejor() {
        return Collections.max(poblacion);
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
}
