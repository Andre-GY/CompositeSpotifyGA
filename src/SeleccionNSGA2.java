import java.util.List;
import java.util.Random;

/**
 * Seleccion de padres para NSGA-II: torneo binario con la comparacion aglomerada
 * (crowded-comparison operator). Entre dos candidatos gana el de menor rank
 * (mejor frente); a igual rank, gana el de mayor crowding distance (zona menos
 * poblada del frente, para preservar la diversidad). No usa el fitness escalar.
 */
public class SeleccionNSGA2 {

    /** Torneo binario aglomerado sobre la poblacion. */
    public static Individuo seleccionar(List<Individuo> poblacion, Random rnd) {
        Individuo a = poblacion.get(rnd.nextInt(poblacion.size()));
        Individuo b = poblacion.get(rnd.nextInt(poblacion.size()));
        return mejorAglomerado(a, b);
    }

    /** Comparacion aglomerada: menor rank; a igual rank, mayor crowding distance. */
    public static Individuo mejorAglomerado(Individuo a, Individuo b) {
        if (a.getRank() < b.getRank()) return a;
        if (b.getRank() < a.getRank()) return b;
        return (a.getCrowdingDistance() >= b.getCrowdingDistance()) ? a : b;
    }
}
