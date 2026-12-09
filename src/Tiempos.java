import java.util.Locale;

/**
 * Cronometro por etapa del algoritmo: acumula el tiempo de cada etapa a lo
 * largo de toda la corrida, para identificar donde se concentra el costo.
 *
 * Uso: long t = System.nanoTime(); ...etapa...; t = tiempos.sumar(Etapa.X, t);
 * (sumar devuelve el instante actual, asi se encadenan etapas seguidas).
 * No cambia la logica del algoritmo; solo mide.
 */
public class Tiempos {

    public enum Etapa {
        CARGA_DATOS("carga de datos"),
        INICIALIZACION("inicializacion (construccion)"),
        SELECCION("seleccion"),
        CRUZAMIENTO("cruzamiento"),
        MUTACION("mutacion"),
        REPARACION("reparacion (beta_min)"),
        EVALUACION("evaluacion (intra/inter)"),
        BUSQUEDA_LOCAL("busqueda local"),
        REEMPLAZO("reemplazo / ordenamiento NSGA-II"),
        METRICAS("registro de metricas (HV/historia)");

        public final String nombre;
        Etapa(String nombre) { this.nombre = nombre; }
    }

    private final long[] acumulado = new long[Etapa.values().length];
    private final long[] llamadas = new long[Etapa.values().length];

    /** Suma al acumulado de la etapa el tiempo desde {@code desde} y devuelve el instante actual. */
    public long sumar(Etapa e, long desde) {
        long ahora = System.nanoTime();
        acumulado[e.ordinal()] += ahora - desde;
        llamadas[e.ordinal()]++;
        return ahora;
    }

    public double segundos(Etapa e) {
        return acumulado[e.ordinal()] / 1e9;
    }

    public long llamadas(Etapa e) {
        return llamadas[e.ordinal()];
    }

    public double totalSegundos() {
        long t = 0;
        for (long a : acumulado) t += a;
        return t / 1e9;
    }

    /** Tabla legible: segundos, porcentaje del total medido y numero de llamadas por etapa. */
    public String reporte() {
        double total = totalSegundos();
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "%-38s %10s %7s %12s%n", "Etapa", "segundos", "%", "llamadas"));
        for (Etapa e : Etapa.values()) {
            double s = segundos(e);
            sb.append(String.format(Locale.ROOT, "%-38s %10.3f %6.1f%% %12d%n",
                    e.nombre, s, total == 0 ? 0 : 100.0 * s / total, llamadas(e)));
        }
        sb.append(String.format(Locale.ROOT, "%-38s %10.3f%n", "TOTAL medido", total));
        return sb.toString();
    }

    /** Encabezado y fila CSV (una columna por etapa, en segundos). */
    public static String encabezadoCsv() {
        StringBuilder sb = new StringBuilder();
        for (Etapa e : Etapa.values()) sb.append(e.name().toLowerCase(Locale.ROOT)).append("_s,");
        return sb.append("total_s").toString();
    }

    public String filaCsv() {
        StringBuilder sb = new StringBuilder();
        for (Etapa e : Etapa.values()) sb.append(String.format(Locale.ROOT, "%.4f,", segundos(e)));
        return sb.append(String.format(Locale.ROOT, "%.4f", totalSegundos())).toString();
    }
}
