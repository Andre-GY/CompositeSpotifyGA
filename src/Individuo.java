import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Individuo implements Comparable<Individuo> {
    private final int kBundles;
    private final int presupuestoMax;
    private final float gamma;
    private final boolean normalizar;
    private final List<Bundle> bundles;
    private final Set<String> trackIdsGlobales;
    private float fitness;
    private float intra;
    private float inter;

    // --- NSGA-II ---
    // Asignados por FrenteNoDominado durante el non-dominated sort / crowding.
    // El AG mono-objetivo nunca los lee; son inertes fuera de NSGA-II.
    private int rank;
    private double crowdingDistance;

    public Individuo(int kBundles, int presupuestoMax, float gamma) {
        this(kBundles, presupuestoMax, gamma, false);
    }

    public Individuo(int kBundles, int presupuestoMax, float gamma, boolean normalizar) {
        this.kBundles = kBundles;
        this.presupuestoMax = presupuestoMax;
        this.gamma = gamma;
        this.normalizar = normalizar;
        this.bundles = new ArrayList<>(kBundles);
        this.trackIdsGlobales = new HashSet<>();
        for (int i = 0; i < kBundles; i++) {
            bundles.add(new Bundle(presupuestoMax));
        }
    }

    public boolean agregar(int idxBundle, Cancion c) {
        if (trackIdsGlobales.contains(c.getTrackId())) return false;
        boolean ok = bundles.get(idxBundle).agregarCancion(c);
        if (ok) trackIdsGlobales.add(c.getTrackId());
        return ok;
    }

    public Cancion eliminarPorIndice(int idxBundle, int idxCancion) {
        Cancion c = bundles.get(idxBundle).eliminarPorIndice(idxCancion);
        if (c != null) trackIdsGlobales.remove(c.getTrackId());
        return c;
    }

    /**
     * Reparacion: completa cada bundle con canciones factibles (no usadas en la solucion,
     * otro artista, que quepan en beta) hasta que tenga al menos "minCanciones" canciones
     * y dure al menos "duracionMin" ms. Es necesaria porque el cruzamiento descarta las
     * canciones ya usadas por otro bundle, y la mutacion y la busqueda local intercambian
     * canciones de distinta duracion, asi que un bundle puede quedar bajo el minimo.
     * Como toda cancion dura menos que beta - duracionMin (9 min < 10 min), siempre cabe
     * una cancion mas en un bundle que no llega al minimo.
     *
     * @return true si se agrego alguna cancion (hay que reevaluar el fitness)
     */
    public boolean reparar(Catalogo catalogo, int minCanciones, int duracionMin, java.util.Random rnd) {
        List<Cancion> todas = catalogo.getCanciones();
        int n = todas.size();
        boolean cambio = false;
        for (int i = 0; i < kBundles; i++) {
            Bundle b = bundles.get(i);
            while (b.tamano() < minCanciones || b.getDuracionTotal() < duracionMin) {
                boolean agregada = false;
                int inicio = rnd.nextInt(n);
                for (int t = 0; t < n && !agregada; t++) {
                    agregada = agregar(i, todas.get((inicio + t) % n));
                }
                if (!agregada) break; // ninguna cancion factible en todo el catalogo
                cambio = true;
            }
        }
        return cambio;
    }

    public boolean contieneTrackGlobal(String trackId) {
        return trackIdsGlobales.contains(trackId);
    }

    public Set<String> getTrackIdsGlobales() {
        return trackIdsGlobales;
    }

    public void inicializarAleatorio(Catalogo catalogo) {
        for (int i = 0; i < kBundles; i++) {
            Bundle b = bundles.get(i);
            int fallos = 0;
            while (fallos < 50 && b.getDuracionTotal() < presupuestoMax) {
                Cancion candidato = catalogo.getCancionAzar();
                if (agregar(i, candidato)) {
                    fallos = 0;
                } else {
                    fallos++;
                }
            }
        }
    }

    public void inicializarGreedy(Catalogo catalogo) {
        final int SAMPLE = 20;
        for (int i = 0; i < kBundles; i++) {
            Bundle b = bundles.get(i);

            int seedTries = 0;
            while (b.tamano() == 0 && seedTries < 50) {
                agregar(i, catalogo.getCancionAzar());
                seedTries++;
            }

            int fallos = 0;
            while (fallos < 50 && b.getDuracionTotal() < presupuestoMax) {
                Cancion mejor = null;
                float mejorAporte = -Float.MAX_VALUE;
                for (int s = 0; s < SAMPLE; s++) {
                    Cancion c = catalogo.getCancionAzar();
                    if (trackIdsGlobales.contains(c.getTrackId())) continue;
                    if (b.contieneArtista(c.getArtistaId())) continue;
                    if (!b.cabe(c)) continue;
                    float aporte = 0f;
                    for (Cancion other : b.getCanciones()) {
                        aporte += c.getSimilitud(other.getTrackId());
                    }
                    if (aporte > mejorAporte) {
                        mejorAporte = aporte;
                        mejor = c;
                    }
                }
                if (mejor != null && agregar(i, mejor)) {
                    fallos = 0;
                } else {
                    fallos++;
                }
            }
        }
    }

    /**
     * Inicializacion por DENSIDAD (problem-aware, para maximizar intra): por cada
     * bundle, siembra con la mejor cancion (buen vecino) entre varias al azar y
     * luego agrega, mediante ESCANEO EXHAUSTIVO de todo el catalogo, la cancion que
     * maximiza (similitud aportada + EPS)/duracion. El numerador premia lo similar;
     * dividir por la duracion premia lo corto (mas canciones por presupuesto = mas
     * pares). Empaqueta cada bundle al maximo. Reusada por el AG y el NSGA-II para
     * extender el alcance de intra. Ver MaxIntra.java para el optimizador dedicado.
     */
    public void inicializarDensidad(Catalogo catalogo) {
        final float EPS = 0.01f;
        List<Cancion> todas = catalogo.getCanciones();
        for (int i = 0; i < kBundles; i++) {
            Bundle b = bundles.get(i);

            // Semilla: mejor vecino disponible entre varios candidatos al azar.
            Cancion seed = null;
            float mejorVecino = -1f;
            for (int intento = 0; intento < 15; intento++) {
                Cancion s = catalogo.getCancionAzar();
                if (trackIdsGlobales.contains(s.getTrackId())) continue;
                if (!b.cabe(s)) continue;
                float mv = -1f;
                for (Cancion c : todas) {
                    if (c == s || trackIdsGlobales.contains(c.getTrackId())) continue;
                    float sim = s.getSimilitud(c.getTrackId());
                    if (sim > mv) mv = sim;
                }
                if (mv > mejorVecino) { mejorVecino = mv; seed = s; }
            }
            if (seed != null) agregar(i, seed);

            // Greedy por densidad (escaneo exhaustivo) hasta que no quepa nada mas.
            while (true) {
                Cancion mejor = null;
                float mejorDens = -1f;
                for (Cancion c : todas) {
                    if (trackIdsGlobales.contains(c.getTrackId())) continue;
                    if (b.contieneArtista(c.getArtistaId())) continue;
                    if (!b.cabe(c)) continue;
                    float contrib = 0f;
                    for (Cancion x : b.getCanciones()) contrib += c.getSimilitud(x.getTrackId());
                    float dens = (contrib + EPS) / c.getDuracion();
                    if (dens > mejorDens) { mejorDens = dens; mejor = c; }
                }
                if (mejor == null) break;
                agregar(i, mejor);
            }
        }
    }

    public float evaluarFitness() {
        float sumaIntra = 0f;
        int paresIntra = 0;
        for (Bundle b : bundles) {
            sumaIntra += b.cohesionIntra();
            int n = b.tamano();
            paresIntra += (n * (n - 1)) / 2;
        }
        // normalizar=true -> componente en escala [0,1] (suma / numero de pares).
        // normalizar=false (baseline) -> suma cruda, sin escalar.
        if (normalizar) {
            intra = paresIntra == 0 ? 0f : sumaIntra / paresIntra;
        } else {
            intra = sumaIntra;
        }

        float sumaInter = 0f;
        int paresInter = 0;
        for (int i = 0; i < bundles.size(); i++) {
            for (int j = i + 1; j < bundles.size(); j++) {
                float maxSim = maxSimilitudEntre(bundles.get(i), bundles.get(j));
                sumaInter += (1f - maxSim);
                paresInter++;
            }
        }
        if (normalizar) {
            inter = paresInter == 0 ? 0f : sumaInter / paresInter;
        } else {
            inter = sumaInter;
        }

        fitness = gamma * intra + (1f - gamma) * inter;
        return fitness;
    }

    private float maxSimilitudEntre(Bundle a, Bundle b) {
        float max = 0f;
        for (Cancion ca : a.getCanciones()) {
            for (Cancion cb : b.getCanciones()) {
                float s = ca.getSimilitud(cb.getTrackId());
                if (s > max) max = s;
            }
        }
        return max;
    }

    public List<Bundle> getBundles() {
        return bundles;
    }

    public Bundle getBundle(int i) {
        return bundles.get(i);
    }

    public float getFitness() {
        return fitness;
    }

    public float getIntra() {
        return intra;
    }

    public float getInter() {
        return inter;
    }

    public int getKBundles() {
        return kBundles;
    }

    public int getPresupuestoMax() {
        return presupuestoMax;
    }

    public float getGamma() {
        return gamma;
    }

    public boolean isNormalizar() {
        return normalizar;
    }

    // --- NSGA-II: rank (indice de frente, 0 = mejor) y crowding distance ---
    public int getRank() {
        return rank;
    }

    public void setRank(int rank) {
        this.rank = rank;
    }

    public double getCrowdingDistance() {
        return crowdingDistance;
    }

    public void setCrowdingDistance(double crowdingDistance) {
        this.crowdingDistance = crowdingDistance;
    }

    @Override
    public int compareTo(Individuo o) {
        return Float.compare(this.fitness, o.fitness);
    }
}
