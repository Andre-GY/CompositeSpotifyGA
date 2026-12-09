import java.util.HashMap;
import java.util.Map;

public class Cancion {
    private final String trackId;
    private String artistaId;
    private int duracion;
    private final Map<String, Float> similitudes;

    public Cancion(String trackId, String artistaId, int duracion) {
        this.trackId = trackId;
        this.artistaId = artistaId;
        this.duracion = duracion;
        this.similitudes = new HashMap<>();
    }

    public String getTrackId() {
        return trackId;
    }

    public String getArtistaId() {
        return artistaId;
    }

    public void setArtistaId(String artistaId) {
        this.artistaId = artistaId;
    }

    public int getDuracion() {
        return duracion;
    }

    public void setDuracion(int duracion) {
        this.duracion = duracion;
    }

    public void addSimilitud(String otroTrackId, float similitud) {
        similitudes.put(otroTrackId, similitud);
    }

    public float getSimilitud(String otroTrackId) {
        // El archivo de Jaccard no trae el par (u,u): una cancion consigo misma es identica,
        // s(u,u) = 1 (si no, la misma cancion en dos bundles daria inter maximo).
        if (trackId.equals(otroTrackId)) return 1f;
        Float s = similitudes.get(otroTrackId);
        return s == null ? 0f : s;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Cancion)) return false;
        return trackId.equals(((Cancion) o).trackId);
    }

    @Override
    public int hashCode() {
        return trackId.hashCode();
    }

    @Override
    public String toString() {
        return "Cancion[" + trackId + ", artista=" + artistaId + ", dur=" + duracion + "ms]";
    }
}
