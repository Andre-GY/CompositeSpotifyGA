import java.util.Random;

public class BusquedaLocal {
    private static final int NUM_CANDIDATOS = 5;

    public static void hillClimbing(Individuo ind, Catalogo catalogo, int iteraciones, Random rnd) {
        float fitnessActual = ind.getFitness();
        for (int it = 0; it < iteraciones; it++) {
            int idxBundle = rnd.nextInt(ind.getKBundles());
            Bundle b = ind.getBundle(idxBundle);
            if (b.tamano() < 2) continue;

            int idxCancion = rnd.nextInt(b.tamano());
            Cancion removida = ind.eliminarPorIndice(idxBundle, idxCancion);
            if (removida == null) continue;

            Cancion mejorCandidato = null;
            float mejorAporte = -Float.MAX_VALUE;
            for (int c = 0; c < NUM_CANDIDATOS; c++) {
                Cancion candidata = catalogo.getCancionAzar();
                if (ind.contieneTrackGlobal(candidata.getTrackId())) continue;
                if (b.contieneArtista(candidata.getArtistaId())) continue;
                if (!b.cabe(candidata)) continue;
                float aporte = aporteSimilitudAlBundle(candidata, b);
                if (aporte > mejorAporte) {
                    mejorAporte = aporte;
                    mejorCandidato = candidata;
                }
            }

            if (mejorCandidato == null) {
                ind.agregar(idxBundle, removida);
                continue;
            }

            ind.agregar(idxBundle, mejorCandidato);
            float nuevoFitness = ind.evaluarFitness();
            if (nuevoFitness > fitnessActual) {
                fitnessActual = nuevoFitness;
            } else {
                ind.eliminarPorIndice(idxBundle, b.tamano() - 1);
                ind.agregar(idxBundle, removida);
            }
        }
        ind.evaluarFitness();
    }

    /**
     * Busqueda local para NSGA-II (multiobjetivo), con aceptacion POR DOMINANCIA.
     *
     * Igual mecanismo que {@link #hillClimbing} (quita una cancion y prueba
     * candidatos que maximicen la cohesion del bundle), pero como no hay un
     * fitness escalar, el criterio de aceptacion es de Pareto: se recalculan los
     * dos objetivos (intra, inter) y el movimiento se REVIERTE solo si el estado
     * anterior DOMINA al nuevo (es decir, si el nuevo empeora en ambos objetivos,
     * o en uno sin mejorar el otro). Asi se aceptan tanto las mejoras claras como
     * los intercambios laterales no dominados (subir intra a costa de inter),
     * que son los que expanden el frente, y solo se rechaza empeorar en sentido
     * de Pareto.
     */
    public static void hillClimbingDominancia(Individuo ind, Catalogo catalogo, int iteraciones, Random rnd) {
        for (int it = 0; it < iteraciones; it++) {
            int idxBundle = rnd.nextInt(ind.getKBundles());
            Bundle b = ind.getBundle(idxBundle);
            if (b.tamano() < 2) continue;

            float intraAntes = ind.getIntra();
            float interAntes = ind.getInter();

            int idxCancion = rnd.nextInt(b.tamano());
            Cancion removida = ind.eliminarPorIndice(idxBundle, idxCancion);
            if (removida == null) continue;

            Cancion mejorCandidato = null;
            float mejorAporte = -Float.MAX_VALUE;
            for (int c = 0; c < NUM_CANDIDATOS; c++) {
                Cancion candidata = catalogo.getCancionAzar();
                if (ind.contieneTrackGlobal(candidata.getTrackId())) continue;
                if (b.contieneArtista(candidata.getArtistaId())) continue;
                if (!b.cabe(candidata)) continue;
                float aporte = aporteSimilitudAlBundle(candidata, b);
                if (aporte > mejorAporte) {
                    mejorAporte = aporte;
                    mejorCandidato = candidata;
                }
            }

            if (mejorCandidato == null) {
                ind.agregar(idxBundle, removida);
                continue;
            }

            ind.agregar(idxBundle, mejorCandidato); // se agrega al final del bundle
            ind.evaluarFitness();                   // recalcula intra e inter
            float intraDesp = ind.getIntra();
            float interDesp = ind.getInter();

            // El estado anterior domina al nuevo -> el movimiento empeora: revertir.
            boolean anteriorDomina = (intraAntes >= intraDesp && interAntes >= interDesp)
                    && (intraAntes > intraDesp || interAntes > interDesp);
            if (anteriorDomina) {
                ind.eliminarPorIndice(idxBundle, b.tamano() - 1); // quitar el candidato agregado
                ind.agregar(idxBundle, removida);
                ind.evaluarFitness();
            }
        }
    }

    private static float aporteSimilitudAlBundle(Cancion c, Bundle b) {
        float suma = 0f;
        for (Cancion other : b.getCanciones()) {
            suma += c.getSimilitud(other.getTrackId());
        }
        return suma;
    }
}
