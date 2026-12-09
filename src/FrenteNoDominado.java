import java.util.ArrayList;
import java.util.List;

/**
 * Utilidades de NSGA-II (Deb et al. 2002) para el Composite Retrieval Problem.
 *
 * Los dos objetivos son intra (cohesion dentro de cada bundle) e inter
 * (diversidad entre bundles), AMBOS a maximizar. La dominancia y el orden de
 * frentes se calculan sobre el par (intra, inter); el fitness escalar del AG
 * mono-objetivo (gamma) se ignora por completo aqui.
 */
public class FrenteNoDominado {

    /**
     * Dominancia de Pareto para maximizacion en ambos objetivos:
     * a domina a b si a es >= que b en intra e inter, y estrictamente > en al
     * menos uno de los dos.
     */
    public static boolean domina(Individuo a, Individuo b) {
        if (a.getIntra() < b.getIntra()) return false;
        if (a.getInter() < b.getInter()) return false;
        // a es >= en ambos; basta con ser estrictamente mejor en alguno.
        return a.getIntra() > b.getIntra() || a.getInter() > b.getInter();
    }

    /**
     * Fast non-dominated sort. Asigna a cada individuo su rank (0 = mejor frente)
     * y devuelve la lista de frentes F0, F1, ... (sin frentes vacios). O(M * N^2).
     */
    public static List<List<Individuo>> fastNonDominatedSort(List<Individuo> pop) {
        int n = pop.size();
        int[] dominadoPor = new int[n];               // n_p: cuantos dominan a p
        List<List<Integer>> dominaA = new ArrayList<>(n); // S_p: a quienes domina p
        for (int i = 0; i < n; i++) dominaA.add(new ArrayList<>());

        List<List<Integer>> frentesIdx = new ArrayList<>();
        List<Integer> f0 = new ArrayList<>();

        for (int p = 0; p < n; p++) {
            Individuo ip = pop.get(p);
            for (int q = 0; q < n; q++) {
                if (p == q) continue;
                Individuo iq = pop.get(q);
                if (domina(ip, iq)) {
                    dominaA.get(p).add(q);
                } else if (domina(iq, ip)) {
                    dominadoPor[p]++;
                }
            }
            if (dominadoPor[p] == 0) {
                ip.setRank(0);
                f0.add(p);
            }
        }
        frentesIdx.add(f0);

        int i = 0;
        while (i < frentesIdx.size() && !frentesIdx.get(i).isEmpty()) {
            List<Integer> siguiente = new ArrayList<>();
            for (int p : frentesIdx.get(i)) {
                for (int q : dominaA.get(p)) {
                    if (--dominadoPor[q] == 0) {
                        pop.get(q).setRank(i + 1);
                        siguiente.add(q);
                    }
                }
            }
            if (siguiente.isEmpty()) break;
            frentesIdx.add(siguiente);
            i++;
        }

        // Convertir indices a listas de Individuos (omitiendo frentes vacios).
        List<List<Individuo>> frentes = new ArrayList<>();
        for (List<Integer> fidx : frentesIdx) {
            if (fidx.isEmpty()) continue;
            List<Individuo> f = new ArrayList<>(fidx.size());
            for (int idx : fidx) f.add(pop.get(idx));
            frentes.add(f);
        }
        return frentes;
    }

    /**
     * Crowding distance dentro de un frente: densidad local de soluciones. Los
     * extremos de cada objetivo reciben distancia infinita (se preservan siempre);
     * el resto acumula, por objetivo, la distancia a sus vecinos normalizada por el
     * rango del objetivo. Escribe el resultado en cada Individuo.
     */
    public static void asignarCrowdingDistance(List<Individuo> frente) {
        int l = frente.size();
        if (l == 0) return;
        for (Individuo ind : frente) ind.setCrowdingDistance(0.0);
        if (l <= 2) {
            for (Individuo ind : frente) ind.setCrowdingDistance(Double.POSITIVE_INFINITY);
            return;
        }

        // Objetivo intra
        frente.sort((a, b) -> Float.compare(a.getIntra(), b.getIntra()));
        frente.get(0).setCrowdingDistance(Double.POSITIVE_INFINITY);
        frente.get(l - 1).setCrowdingDistance(Double.POSITIVE_INFINITY);
        float rangoIntra = frente.get(l - 1).getIntra() - frente.get(0).getIntra();
        if (rangoIntra > 0) {
            for (int i = 1; i < l - 1; i++) {
                double d = frente.get(i).getCrowdingDistance();
                if (Double.isInfinite(d)) continue;
                d += (frente.get(i + 1).getIntra() - frente.get(i - 1).getIntra()) / rangoIntra;
                frente.get(i).setCrowdingDistance(d);
            }
        }

        // Objetivo inter
        frente.sort((a, b) -> Float.compare(a.getInter(), b.getInter()));
        frente.get(0).setCrowdingDistance(Double.POSITIVE_INFINITY);
        frente.get(l - 1).setCrowdingDistance(Double.POSITIVE_INFINITY);
        float rangoInter = frente.get(l - 1).getInter() - frente.get(0).getInter();
        if (rangoInter > 0) {
            for (int i = 1; i < l - 1; i++) {
                double d = frente.get(i).getCrowdingDistance();
                if (Double.isInfinite(d)) continue;
                d += (frente.get(i + 1).getInter() - frente.get(i - 1).getInter()) / rangoInter;
                frente.get(i).setCrowdingDistance(d);
            }
        }
    }
}
