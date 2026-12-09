import java.util.List;
import java.util.Random;

/**
 * Estrategias de seleccion de padres, elegibles por parametro.
 *
 *  - torneo: se sortean 'torneoTam' individuos al azar y gana el de mejor fitness.
 *  - ruleta: seleccion proporcional al fitness (los mejores tienen mas probabilidad).
 *  - aleatorio: padre elegido al azar (sin presion selectiva). Es la peor opcion;
 *    se incluye solo como punto de comparacion para mostrar el contraste.
 */
public class Seleccion {

    public static Individuo seleccionar(List<Individuo> poblacion, Config cfg, Random rnd) {
        switch (cfg.seleccion()) {
            case "ruleta":
                return ruleta(poblacion, rnd);
            case "aleatorio":
                return aleatorio(poblacion, rnd);
            case "torneo":
            default:
                return torneo(poblacion, cfg.torneoTam(), rnd);
        }
    }

    /** Seleccion aleatoria pura: un individuo al azar, sin presion selectiva. */
    public static Individuo aleatorio(List<Individuo> poblacion, Random rnd) {
        return poblacion.get(rnd.nextInt(poblacion.size()));
    }

    /** Torneo: el mejor de 'tam' candidatos sorteados al azar. */
    public static Individuo torneo(List<Individuo> poblacion, int tam, Random rnd) {
        Individuo mejor = poblacion.get(rnd.nextInt(poblacion.size()));
        for (int i = 1; i < tam; i++) {
            Individuo c = poblacion.get(rnd.nextInt(poblacion.size()));
            if (c.getFitness() > mejor.getFitness()) {
                mejor = c;
            }
        }
        return mejor;
    }

    /**
     * Ruleta proporcional al fitness. Requiere fitness no negativo
     * (se cumple: intra e inter son sumas de valores >= 0).
     */
    public static Individuo ruleta(List<Individuo> poblacion, Random rnd) {
        double total = 0;
        for (Individuo ind : poblacion) {
            total += Math.max(0f, ind.getFitness());
        }
        if (total <= 0) {
            // Todos en cero: cae a uniforme para no dividir por cero.
            return poblacion.get(rnd.nextInt(poblacion.size()));
        }
        double r = rnd.nextDouble() * total;
        double acumulado = 0;
        for (Individuo ind : poblacion) {
            acumulado += Math.max(0f, ind.getFitness());
            if (acumulado >= r) {
                return ind;
            }
        }
        return poblacion.get(poblacion.size() - 1);
    }
}
