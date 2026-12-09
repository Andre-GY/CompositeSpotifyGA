import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Operadores de mutacion, elegibles por parametro:
 *
 *  - porItem (BASELINE): recorre item por item de cada bundle y, con probabilidad
 *    'probMutacion', reemplaza ese item por una cancion al azar valida del catalogo.
 *    Es la mutacion clasica/simple que se usa en la configuracion base.
 *
 *  - porSimilitud (memetica): elimina el item con menor similitud del bundle y prueba
 *    candidatos buscando el que mas aporte.
 *
 *  - porSwap (memetica): intercambia entre dos bundles las canciones mas afines al otro.
 *
 *  - dual: 50/50 entre porSimilitud y porSwap.
 */
public class Mutacion {

    private static final int NUM_CANDIDATOS = 5;

    /** Despacha al operador indicado en la configuracion. */
    public static void aplicar(Individuo ind, Catalogo catalogo, Config cfg, Random rnd) {
        switch (cfg.mutacion()) {
            case "porSimilitud":
                porSimilitud(ind, catalogo, rnd);
                break;
            case "porSwap":
                porSwapBundles(ind, rnd);
                break;
            case "dual":
                if (rnd.nextBoolean()) porSimilitud(ind, catalogo, rnd);
                else porSwapBundles(ind, rnd);
                break;
            case "porItem":
            default:
                porItem(ind, catalogo, cfg.probMutacion(), rnd);
                break;
        }
    }

    /**
     * Mutacion baseline: pasa por cada item de cada bundle y, con probabilidad
     * 'probItem', lo reemplaza por una cancion al azar valida del catalogo.
     */
    public static void porItem(Individuo ind, Catalogo catalogo, double probItem, Random rnd) {
        for (int i = 0; i < ind.getKBundles(); i++) {
            Bundle b = ind.getBundle(i);
            // Snapshot para no saltarse/repetir items mientras se modifica el bundle.
            List<Cancion> snapshot = new ArrayList<>(b.getCanciones());
            for (Cancion actual : snapshot) {
                if (rnd.nextDouble() >= probItem) continue;
                int idx = b.getCanciones().indexOf(actual);
                if (idx < 0) continue;
                Cancion removida = ind.eliminarPorIndice(i, idx);
                if (removida == null) continue;

                boolean reemplazado = false;
                for (int t = 0; t < NUM_CANDIDATOS; t++) {
                    Cancion cand = catalogo.getCancionAzar();
                    if (ind.contieneTrackGlobal(cand.getTrackId())) continue;
                    if (b.contieneArtista(cand.getArtistaId())) continue;
                    if (!b.cabe(cand)) continue;
                    if (ind.agregar(i, cand)) {
                        reemplazado = true;
                        break;
                    }
                }
                if (!reemplazado) {
                    ind.agregar(i, removida); // revertir si no se pudo reemplazar
                }
            }
        }
    }

    public static void porSimilitud(Individuo ind, Catalogo catalogo, Random rnd) {
        int i = rnd.nextInt(ind.getKBundles());
        Bundle b = ind.getBundle(i);
        if (b.tamano() == 0) return;

        int idxMenor = indiceCancionMenorSimilitud(b);
        Cancion removida = ind.eliminarPorIndice(i, idxMenor);
        if (removida == null) return;

        Cancion mejorCandidato = null;
        float mejorAporte = -Float.MAX_VALUE;
        for (int c = 0; c < NUM_CANDIDATOS; c++) {
            Cancion candidata = catalogo.getCancionAzar();
            if (ind.contieneTrackGlobal(candidata.getTrackId())) continue;
            if (b.contieneArtista(candidata.getArtistaId())) continue;
            if (!b.cabe(candidata)) continue;
            float aporte = aporteSimilitud(candidata, b);
            if (aporte > mejorAporte) {
                mejorAporte = aporte;
                mejorCandidato = candidata;
            }
        }

        if (mejorCandidato != null && ind.agregar(i, mejorCandidato)) {
            return;
        }
        ind.agregar(i, removida);
    }

    public static void porSwapBundles(Individuo ind, Random rnd) {
        int k = ind.getKBundles();
        if (k < 2) return;

        int i = rnd.nextInt(k);
        int j = rnd.nextInt(k);
        while (j == i) j = rnd.nextInt(k);

        Bundle a = ind.getBundle(i);
        Bundle b = ind.getBundle(j);
        if (a.tamano() == 0 || b.tamano() == 0) return;

        int idxA = indiceCancionMasSimilarA(a, b);
        int idxB = indiceCancionMasSimilarA(b, a);

        Cancion songA = ind.eliminarPorIndice(i, idxA);
        Cancion songB = ind.eliminarPorIndice(j, idxB);
        if (songA == null || songB == null) {
            if (songA != null) ind.agregar(i, songA);
            if (songB != null) ind.agregar(j, songB);
            return;
        }

        if (!ind.agregar(i, songB)) {
            ind.agregar(i, songA);
            ind.agregar(j, songB);
            return;
        }

        if (!ind.agregar(j, songA)) {
            ind.eliminarPorIndice(i, a.tamano() - 1);
            ind.agregar(i, songA);
            ind.agregar(j, songB);
        }
    }

    private static int indiceCancionMenorSimilitud(Bundle b) {
        List<Cancion> canciones = b.getCanciones();
        int n = canciones.size();
        int idxMenor = 0;
        float menorSuma = Float.MAX_VALUE;
        for (int j = 0; j < n; j++) {
            Cancion cj = canciones.get(j);
            float suma = 0f;
            for (int k = 0; k < n; k++) {
                if (k == j) continue;
                suma += cj.getSimilitud(canciones.get(k).getTrackId());
            }
            if (suma < menorSuma) {
                menorSuma = suma;
                idxMenor = j;
            }
        }
        return idxMenor;
    }

    private static int indiceCancionMasSimilarA(Bundle source, Bundle target) {
        List<Cancion> canciones = source.getCanciones();
        int n = canciones.size();
        int idxMejor = 0;
        float mejorSuma = -Float.MAX_VALUE;
        for (int x = 0; x < n; x++) {
            Cancion c = canciones.get(x);
            float suma = 0f;
            for (Cancion t : target.getCanciones()) {
                suma += c.getSimilitud(t.getTrackId());
            }
            if (suma > mejorSuma) {
                mejorSuma = suma;
                idxMejor = x;
            }
        }
        return idxMejor;
    }

    private static float aporteSimilitud(Cancion c, Bundle b) {
        float suma = 0f;
        for (Cancion other : b.getCanciones()) {
            suma += c.getSimilitud(other.getTrackId());
        }
        return suma;
    }
}
