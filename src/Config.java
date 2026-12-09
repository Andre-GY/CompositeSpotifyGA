import java.io.FileReader;
import java.io.IOException;
import java.util.Properties;
import java.util.Random;

/**
 * Configuracion parametrizable del algoritmo genetico.
 * Lee todos los parametros desde un archivo .properties (texto clave=valor).
 * Si una clave no esta presente, se usa el valor por defecto (baseline clasico).
 *
 * Idea: cambiar el comportamiento del AG (cruzamiento, mutacion, seleccion de
 * padres, extensiones memeticas, etc.) editando solo el archivo de configuracion,
 * sin tocar el codigo. Asi se pueden lanzar muchos experimentos cambiando un valor.
 */
public class Config {

    private final Properties p = new Properties();
    private final Random rnd;

    /** Configuracion por defecto (sin archivo). */
    public Config() {
        this.rnd = new Random();
    }

    /** Carga la configuracion desde un archivo .properties. */
    public Config(String ruta) throws IOException {
        try (FileReader fr = new FileReader(ruta)) {
            p.load(fr);
        }
        long semilla = getLong("semilla", -1);
        this.rnd = (semilla >= 0) ? new Random(semilla) : new Random();
    }

    public Random rnd() {
        return rnd;
    }

    /** Sobreescribe un parametro en tiempo de ejecucion (lo usa Experimento para barrer valores). */
    public void set(String k, String v) {
        p.setProperty(k, v);
    }

    // --------- Lectores genericos ---------
    public String getStr(String k, String def) {
        String v = p.getProperty(k);
        return v == null ? def : v.trim();
    }

    public int getInt(String k, int def) {
        String v = p.getProperty(k);
        return v == null ? def : Integer.parseInt(v.trim());
    }

    public long getLong(String k, long def) {
        String v = p.getProperty(k);
        return v == null ? def : Long.parseLong(v.trim());
    }

    public float getFloat(String k, float def) {
        String v = p.getProperty(k);
        return v == null ? def : Float.parseFloat(v.trim());
    }

    public double getDouble(String k, double def) {
        String v = p.getProperty(k);
        return v == null ? def : Double.parseDouble(v.trim());
    }

    public boolean getBool(String k, boolean def) {
        String v = p.getProperty(k);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    // --------- Parametros del problema ---------
    public int poblacion()       { return getInt("poblacion", 20); }
    public int generaciones()    { return getInt("generaciones", 500); }
    public int kBundles()        { return getInt("kBundles", 8); }
    public int presupuestoMax()  { return getInt("presupuestoMax", 3_600_000); }
    public float gamma()         { return getFloat("gamma", 0.5f); }

    // --------- Minimo por bundle (restriccion beta_min): duracion >= 50 min ---------
    // duracionMinBundle=0 y minCancionesBundle=0 desactivan la reparacion (comportamiento anterior).
    public int duracionMinBundle()  { return getInt("duracionMinBundle", 3_000_000); }
    public int minCancionesBundle() { return getInt("minCancionesBundle", 1); }

    /** Repara el individuo segun los minimos de la configuracion; true si cambio. */
    public boolean reparar(Individuo ind, Catalogo catalogo, Random rnd) {
        return ind.reparar(catalogo, minCancionesBundle(), duracionMinBundle(), rnd);
    }

    // --------- Carpeta de datos (instancia): "." = archivos en la raiz del proyecto
    // (instancia de 500 canciones). Otra carpeta = otra instancia con los mismos 4 archivos. ---------
    public String dataDir()      { return getStr("dataDir", "."); }

    // --------- Funcion objetivo ---------
    // false (baseline) = suma cruda (valores sin escalar).
    // true             = componentes normalizadas a [0,1].
    public boolean normalizar()  { return getBool("normalizar", false); }

    // --------- Seleccion de padres: ruleta | torneo ---------
    public String seleccion()    { return getStr("seleccion", "torneo"); }
    public int torneoTam()       { return getInt("torneoTam", 2); }

    // --------- Cruzamiento: unPuntoAleatorio | unPuntoFijo | dosPuntos ---------
    public String cruzamiento()      { return getStr("cruzamiento", "unPuntoAleatorio"); }
    public double probCruzamiento()  { return getDouble("probCruzamiento", 0.8); }

    // --------- Mutacion: porItem | porSimilitud | porSwap | dual ---------
    public String mutacion()     { return getStr("mutacion", "porItem"); }
    // Para porItem: probabilidad de mutar cada item (baseline ~0.1).
    // Para el resto: probabilidad de mutar cada hijo.
    public double probMutacion() { return getDouble("probMutacion", 0.1); }

    // --------- Inicializacion: aleatoria | greedy | hibrida ---------
    public String inicializacion()   { return getStr("inicializacion", "aleatoria"); }
    public double greedyPorcentaje() { return getDouble("greedyPorcentaje", 0.3); }

    // --------- Estrategia de reemplazo / bucle ---------
    // generacional (baseline clasico) | estacionario (steady-state, las extensiones).
    public String estrategia()   { return getStr("estrategia", "generacional"); }
    public boolean elitismo()    { return getBool("elitismo", true); }
    // Solo aplica si estrategia=estacionario: crowding | peor
    public String reemplazo()    { return getStr("reemplazo", "crowding"); }
    public int crowdingFactor()  { return getInt("crowdingFactor", 5); }

    // --------- Extension memetica: busqueda local (hill-climbing) ---------
    public boolean busquedaLocal() { return getBool("busquedaLocal", false); }
    public int iteracionesBL()     { return getInt("iteracionesBL", 5); }

    /** Resumen legible de la configuracion para imprimir al inicio. */
    public String resumen() {
        StringBuilder sb = new StringBuilder();
        sb.append("  poblacion        = ").append(poblacion()).append('\n');
        sb.append("  generaciones     = ").append(generaciones()).append('\n');
        sb.append("  kBundles         = ").append(kBundles()).append('\n');
        sb.append("  dataDir          = ").append(dataDir()).append('\n');
        sb.append("  presupuestoMax   = ").append(presupuestoMax()).append('\n');
        sb.append("  duracionMinBundle= ").append(duracionMinBundle()).append('\n');
        sb.append("  minCanciones     = ").append(minCancionesBundle()).append('\n');
        sb.append("  gamma            = ").append(gamma()).append('\n');
        sb.append("  normalizar       = ").append(normalizar()).append('\n');
        sb.append("  estrategia       = ").append(estrategia()).append('\n');
        sb.append("  seleccion        = ").append(seleccion());
        if (seleccion().equals("torneo")) sb.append(" (tam=").append(torneoTam()).append(')');
        sb.append('\n');
        sb.append("  cruzamiento      = ").append(cruzamiento())
          .append(" (p=").append(probCruzamiento()).append(")\n");
        sb.append("  mutacion         = ").append(mutacion())
          .append(" (p=").append(probMutacion()).append(")\n");
        sb.append("  inicializacion   = ").append(inicializacion());
        if (inicializacion().equals("hibrida")) sb.append(" (greedy=").append(greedyPorcentaje()).append(')');
        sb.append('\n');
        sb.append("  elitismo         = ").append(elitismo()).append('\n');
        if (estrategia().equals("estacionario")) {
            sb.append("  reemplazo        = ").append(reemplazo());
            if (reemplazo().equals("crowding")) sb.append(" (factor=").append(crowdingFactor()).append(')');
            sb.append('\n');
        }
        sb.append("  busquedaLocal    = ").append(busquedaLocal());
        if (busquedaLocal()) sb.append(" (iter=").append(iteracionesBL()).append(')');
        sb.append('\n');
        return sb.toString();
    }
}
