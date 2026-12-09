import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class Bundle {
    private final int presupuestoMax;
    private final List<Cancion> canciones;
    private final Set<String> artistasUsados;
    private final Set<String> trackIdsUsados;
    private int duracionTotal;
    private static final Random rnd = new Random();

    public Bundle(int presupuestoMax) {
        this.presupuestoMax = presupuestoMax;
        this.canciones = new ArrayList<>();
        this.artistasUsados = new HashSet<>();
        this.trackIdsUsados = new HashSet<>();
        this.duracionTotal = 0;
    }

    public boolean agregarCancion(Cancion c) {
        if (trackIdsUsados.contains(c.getTrackId())) return false;
        if (artistasUsados.contains(c.getArtistaId())) return false;
        if (duracionTotal + c.getDuracion() > presupuestoMax) return false;
        canciones.add(c);
        artistasUsados.add(c.getArtistaId());
        trackIdsUsados.add(c.getTrackId());
        duracionTotal += c.getDuracion();
        return true;
    }

    public Cancion eliminarAleatoria() {
        if (canciones.isEmpty()) return null;
        int idx = rnd.nextInt(canciones.size());
        return eliminarPorIndice(idx);
    }

    public Cancion eliminarPorIndice(int idx) {
        if (idx < 0 || idx >= canciones.size()) return null;
        Cancion c = canciones.remove(idx);
        artistasUsados.remove(c.getArtistaId());
        trackIdsUsados.remove(c.getTrackId());
        duracionTotal -= c.getDuracion();
        return c;
    }

    public boolean contieneArtista(String artistaId) {
        return artistasUsados.contains(artistaId);
    }

    public boolean contieneTrack(String trackId) {
        return trackIdsUsados.contains(trackId);
    }

    public boolean cabe(Cancion c) {
        return duracionTotal + c.getDuracion() <= presupuestoMax;
    }

    public List<Cancion> getCanciones() {
        return canciones;
    }

    public int tamano() {
        return canciones.size();
    }

    public int getDuracionTotal() {
        return duracionTotal;
    }

    public int getPresupuestoMax() {
        return presupuestoMax;
    }

    public float cohesionIntra() {
        float suma = 0;
        int n = canciones.size();
        for (int i = 0; i < n; i++) {
            String idI = canciones.get(i).getTrackId();
            for (int j = i + 1; j < n; j++) {
                suma += canciones.get(j).getSimilitud(idI);
            }
        }
        return suma;
    }
}
