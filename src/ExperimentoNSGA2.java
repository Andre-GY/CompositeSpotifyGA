import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/**
 * Experimento del NSGA-II (espejo de {@link Experimento}). Corre R veces el
 * algoritmo con la configuracion de un .properties y vuelca tres CSV en exp.dir:
 *
 *   nsga2_frente.csv       : run,sol_idx,intra,inter   (todos los puntos de F0 por corrida)
 *   nsga2_metricas.csv     : run,hypervolume,tamano_frente,time_ms
 *   nsga2_convergencia.csv : run,generation,hypervolume  (curva de convergencia del HV)
 *   tiempos_etapas.csv     : run, segundos por etapa (ver {@link Tiempos}), carga del catalogo
 *
 * Estos alimentan a analizar_nsga2.py (frente de Pareto, comparacion contra el
 * barrido de gamma del mono-objetivo, y distribucion/convergencia del HV).
 */
public class ExperimentoNSGA2 {

    public static void main(String[] args) throws IOException {
        String ruta = (args.length > 0) ? args[0] : "config_nsga2.properties";
        Config cfg;
        if (new File(ruta).exists()) {
            cfg = new Config(ruta);
            System.out.println("Configuracion cargada de: " + ruta);
        } else {
            cfg = new Config();
            System.out.println("Sin archivo de configuracion; usando valores por defecto.");
        }

        int corridas = cfg.getInt("exp.corridas", 30);
        String dir = cfg.getStr("exp.dir", "resultados/nsga2");
        double refIntra = cfg.getDouble("hv.refIntra", 0.0);
        double refInter = cfg.getDouble("hv.refInter", 0.0);

        String csvFrente = dir + "/nsga2_frente.csv";
        String csvMetricas = dir + "/nsga2_metricas.csv";
        String csvConvergencia = dir + "/nsga2_convergencia.csv";

        System.out.println("=========================================");
        System.out.println("EXPERIMENTO NSGA-II");
        System.out.println("=========================================");
        System.out.println("Corridas       : " + corridas);
        System.out.println("Poblacion      : " + cfg.poblacion());
        System.out.println("Generaciones   : " + cfg.generaciones());
        System.out.println("Inicializacion : " + cfg.inicializacion());
        System.out.println("Cruzamiento    : " + cfg.cruzamiento());
        System.out.println("Mutacion       : " + cfg.mutacion());
        System.out.println("busquedaLocal  : " + cfg.busquedaLocal());
        System.out.println("normalizar     : " + cfg.normalizar());
        System.out.println("Ref HV         : (" + refIntra + ", " + refInter + ")");
        System.out.println("Salida         : " + dir + "/");
        System.out.println("=========================================");

        Files.createDirectories(Paths.get(dir));

        System.out.println("Cargando catalogo...");
        Catalogo catalogo = new Catalogo();
        catalogo.setRandom(cfg.rnd());
        long tCarga = System.nanoTime();
        catalogo.cargar(cfg.dataDir());
        double segCarga = (System.nanoTime() - tCarga) / 1e9;
        System.out.println("Catalogo cargado: " + catalogo.tamano() + " canciones (" + segCarga + " s)\n");

        try (BufferedWriter frenteW = new BufferedWriter(new FileWriter(csvFrente));
             BufferedWriter metricasW = new BufferedWriter(new FileWriter(csvMetricas));
             BufferedWriter convW = new BufferedWriter(new FileWriter(csvConvergencia));
             BufferedWriter tiemposW = new BufferedWriter(new FileWriter(dir + "/tiempos_etapas.csv"))) {

            frenteW.write("run,sol_idx,intra,inter\n");
            metricasW.write("run,hypervolume,tamano_frente,time_ms\n");
            convW.write("run,generation,hypervolume\n");
            // carga_catalogo_s se mide una sola vez (no esta incluida en total_s).
            tiemposW.write("run," + Tiempos.encabezadoCsv() + ",carga_catalogo_s\n");

            long tInicioTotal = System.currentTimeMillis();

            for (int run = 1; run <= corridas; run++) {
                NSGA2 nsga = new NSGA2(catalogo, cfg);
                nsga.setVerbose(false);
                nsga.setGrabarHistoria(true);

                long t0 = System.currentTimeMillis();
                List<Individuo> frente = nsga.ejecutar();
                long tCorrida = System.currentTimeMillis() - t0;

                double hv = Metricas.hypervolume2D(frente, refIntra, refInter);

                int idx = 0;
                for (Individuo ind : frente) {
                    frenteW.write(run + "," + (idx++) + "," + ind.getIntra() + "," + ind.getInter() + "\n");
                }
                metricasW.write(run + "," + hv + "," + frente.size() + "," + tCorrida + "\n");

                tiemposW.write(run + "," + nsga.getTiempos().filaCsv() + "," + segCarga + "\n");

                double[] hist = nsga.getHistoriaHV();
                for (int g = 0; g < hist.length; g++) {
                    convW.write(run + "," + g + "," + hist[g] + "\n");
                }

                System.out.println("Run " + run + "/" + corridas
                        + " - |frente|=" + frente.size()
                        + " | HV=" + hv
                        + " | " + tCorrida + " ms");
            }

            long tTotal = System.currentTimeMillis() - tInicioTotal;
            System.out.println("\n=========================================");
            System.out.println("Experimento terminado en " + tTotal + " ms (" + (tTotal / 1000) + " s)");
            System.out.println("CSVs guardados en: " + dir + "/");
            System.out.println("=========================================");
        }
    }
}
