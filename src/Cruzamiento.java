import java.util.Random;

/**
 * Operadores de cruzamiento a nivel de cromosoma (vector de k bundles),
 * elegibles por parametro:
 *
 *  - unPuntoFijo:      corte fijo en k/2.
 *  - unPuntoAleatorio: corte al azar en 1..k-1.
 *  - dosPuntos:        dos cortes al azar; se intercambia el segmento central.
 *
 * Todos generan 2 hijos factibles por construccion (cada bundle respeta beta y alfa
 * porque se copian canciones que ya cumplian las restricciones; los duplicados
 * globales se descartan al agregar).
 */
public class Cruzamiento {

    /** Despacha al operador indicado en la configuracion. */
    public static Individuo[] cruzar(Individuo p1, Individuo p2, Config cfg, Random rnd) {
        int k = p1.getKBundles();
        switch (cfg.cruzamiento()) {
            case "unPuntoFijo":
                return unPunto(p1, p2, k / 2);
            case "dosPuntos":
                return dosPuntos(p1, p2, rnd);
            case "unPuntoAleatorio":
            default:
                return unPunto(p1, p2, 1 + rnd.nextInt(k - 1));
        }
    }

    /** Cruzamiento de un punto con corte dado. */
    public static Individuo[] unPunto(Individuo p1, Individuo p2, int corte) {
        int k = p1.getKBundles();
        Individuo h1 = nuevoHijo(p1);
        Individuo h2 = nuevoHijo(p1);

        for (int i = 0; i < k; i++) {
            Bundle fuenteH1 = (i < corte) ? p1.getBundle(i) : p2.getBundle(i);
            Bundle fuenteH2 = (i < corte) ? p2.getBundle(i) : p1.getBundle(i);
            copiarCanciones(fuenteH1, h1, i);
            copiarCanciones(fuenteH2, h2, i);
        }
        return new Individuo[]{h1, h2};
    }

    /** Cruzamiento de dos puntos: se intercambia el segmento [c1, c2). */
    public static Individuo[] dosPuntos(Individuo p1, Individuo p2, Random rnd) {
        int k = p1.getKBundles();
        int c1 = rnd.nextInt(k);
        int c2 = rnd.nextInt(k);
        if (c1 > c2) { int t = c1; c1 = c2; c2 = t; }

        Individuo h1 = nuevoHijo(p1);
        Individuo h2 = nuevoHijo(p1);

        for (int i = 0; i < k; i++) {
            boolean dentro = (i >= c1 && i < c2);
            Bundle fuenteH1 = dentro ? p2.getBundle(i) : p1.getBundle(i);
            Bundle fuenteH2 = dentro ? p1.getBundle(i) : p2.getBundle(i);
            copiarCanciones(fuenteH1, h1, i);
            copiarCanciones(fuenteH2, h2, i);
        }
        return new Individuo[]{h1, h2};
    }

    private static Individuo nuevoHijo(Individuo molde) {
        return new Individuo(molde.getKBundles(), molde.getPresupuestoMax(),
                molde.getGamma(), molde.isNormalizar());
    }

    private static void copiarCanciones(Bundle fuente, Individuo destino, int idxBundle) {
        for (Cancion c : fuente.getCanciones()) {
            destino.agregar(idxBundle, c);
        }
    }
}
