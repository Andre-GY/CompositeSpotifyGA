import java.util.ArrayList;
import java.util.List;

/**
 * Indicadores de calidad para el frente de Pareto (objetivos intra e inter,
 * ambos a maximizar).
 */
public class Metricas {

    /**
     * Frente no dominado (F0) de una poblacion: los individuos que no son
     * dominados por ningun otro. Util cuando el rank no esta asignado o para
     * recalcularlo de forma independiente.
     */
    public static List<Individuo> frenteNoDominado(List<Individuo> pop) {
        List<Individuo> frente = new ArrayList<>();
        for (Individuo p : pop) {
            boolean dominado = false;
            for (Individuo q : pop) {
                if (q == p) continue;
                if (FrenteNoDominado.domina(q, p)) { dominado = true; break; }
            }
            if (!dominado) frente.add(p);
        }
        return frente;
    }

    /**
     * Hipervolumen 2D para maximizacion: area del plano dominada por el frente y
     * acotada por debajo/izquierda por el punto de referencia (refIntra, refInter),
     * que debe ser peor que cualquier solucion (por defecto (0,0), pues intra e
     * inter son sumas no negativas).
     *
     * Metodo: se descartan los puntos que no superan la referencia, se ordenan por
     * intra descendente y se acumulan franjas horizontales. El guardado y > prevY
     * hace el calculo robusto ante puntos dominados o duplicados que pudieran
     * colarse en la lista.
     */
    public static double hypervolume2D(List<Individuo> frente, double refIntra, double refInter) {
        List<double[]> pts = new ArrayList<>();
        for (Individuo ind : frente) {
            double x = ind.getIntra();
            double y = ind.getInter();
            if (x > refIntra && y > refInter) pts.add(new double[]{x, y});
        }
        if (pts.isEmpty()) return 0.0;

        // Ordenar por intra (x) descendente.
        pts.sort((p, q) -> Double.compare(q[0], p[0]));

        double hv = 0.0;
        double prevY = refInter;
        for (double[] p : pts) {
            double x = p[0];
            double y = p[1];
            if (y > prevY) {
                hv += (x - refIntra) * (y - prevY);
                prevY = y;
            }
        }
        return hv;
    }
}
