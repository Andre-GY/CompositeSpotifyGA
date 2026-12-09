import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class Catalogo {
    private final List<Cancion> canciones = new ArrayList<>();
    private final Map<String, Cancion> indicePorId = new HashMap<>();
    private Random rnd = new Random();

    /** Permite compartir el generador aleatorio del algoritmo (semilla reproducible). */
    public void setRandom(Random rnd) {
        this.rnd = rnd;
    }

    /** Carga la instancia desde la raiz del proyecto (instancia de 500 canciones). */
    public void cargar() throws IOException {
        cargar(".");
    }

    /**
     * Carga la instancia desde la carpeta indicada (ej. "datos_otra_instancia").
     * Usa "." para los archivos sueltos en la raiz del proyecto (instancia de 500).
     */
    public void cargar(String dataDir) throws IOException {
        cargarCanciones(dataDir);
        cargarArtistas(dataDir);
        cargarDuraciones(dataDir);
        cargarSimilitudes(dataDir);
    }

    private String ruta(String dataDir, String archivo) {
        return (dataDir == null || dataDir.equals(".")) ? archivo : dataDir + "/" + archivo;
    }

    private void cargarCanciones(String dataDir) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(ruta(dataDir, "track_album.txt")))) {
            String linea;
            while ((linea = br.readLine()) != null) {
                String[] partes = linea.split(" ");
                if (partes.length < 1) continue;
                String trackId = partes[0];
                Cancion c = new Cancion(trackId, "", 0);
                canciones.add(c);
                indicePorId.put(trackId, c);
            }
        }
    }

    private void cargarArtistas(String dataDir) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(ruta(dataDir, "track_artist.txt")))) {
            String linea;
            while ((linea = br.readLine()) != null) {
                String[] partes = linea.split(" ");
                if (partes.length < 2) continue;
                Cancion c = indicePorId.get(partes[0]);
                if (c != null) c.setArtistaId(partes[1]);
            }
        }
    }

    private void cargarDuraciones(String dataDir) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(ruta(dataDir, "track_duration.txt")))) {
            String linea;
            while ((linea = br.readLine()) != null) {
                String[] partes = linea.split(" ");
                if (partes.length < 2) continue;
                Cancion c = indicePorId.get(partes[0]);
                if (c != null) c.setDuracion(Integer.parseInt(partes[1]));
            }
        }
    }

    private void cargarSimilitudes(String dataDir) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(ruta(dataDir, "jaccard_similarity.txt")))) {
            String linea;
            while ((linea = br.readLine()) != null) {
                String[] partes = linea.split(" ");
                if (partes.length < 3) continue;
                Cancion c1 = indicePorId.get(partes[0]);
                Cancion c2 = indicePorId.get(partes[1]);
                if (c1 == null || c2 == null) continue;
                float s = Float.parseFloat(partes[2]);
                c1.addSimilitud(partes[1], s);
                c2.addSimilitud(partes[0], s);
            }
        }
    }

    public List<Cancion> getCanciones() {
        return canciones;
    }

    public int tamano() {
        return canciones.size();
    }

    public Cancion getCancionAzar() {
        return canciones.get(rnd.nextInt(canciones.size()));
    }

    public Cancion getCancionPorId(String trackId) {
        return indicePorId.get(trackId);
    }
}
