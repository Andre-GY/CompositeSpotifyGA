import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Experimento parametrizable. Lee la configuracion base de un archivo .properties
 * y barre UNA etapa (factor) a la vez sobre los valores indicados, dejando el
 * resto de parametros fijos en lo que diga el archivo (p.ej. el baseline):
 *
 *   exp.corridas = 30
 *   exp.factor   = mutacion              (que etapa/parametro variar)
 *   exp.valores  = porItem,porSimilitud,porSwap,dual   (sus opciones)
 *   exp.gammas   = 0.0,0.25,0.5,0.75,1.0
 *
 * Por compatibilidad, si no se define exp.factor/exp.valores se barre la
 * seleccion usando exp.seleccion (comportamiento antiguo).
 *
 * El resto de parametros (poblacion, generaciones, inicializacion, cruzamiento,
 * etc.) se toman del archivo: cambiando el archivo se lanza otro experimento
 * sin tocar el codigo.
 *
 * Salidas (exp.dir, por defecto resultados/). La primera columna 'factor' lleva
 * el valor de la etapa barrida (ruleta/torneo, greedy/aleatoria, porItem/...):
 *   convergencia.csv : factor,gamma,run,generation,best_fitness
 *   final_fitness.csv: factor,gamma,run,best_fitness,intra,inter,diversidad,time_ms
 */
public class Experimento {

    public static void main(String[] args) throws IOException {
        String ruta = (args.length > 0) ? args[0] : "config.properties";
        Config cfg;
        if (new File(ruta).exists()) {
            cfg = new Config(ruta);
            System.out.println("Configuracion cargada de: " + ruta);
        } else {
            cfg = new Config();
            System.out.println("Sin archivo de configuracion; usando valores por defecto.");
        }

        int corridas = cfg.getInt("exp.corridas", 30);
        // Etapa (factor) a barrer y sus valores. Por compatibilidad, si no se
        // definen exp.factor/exp.valores se barre la seleccion (comportamiento antiguo).
        String factor = cfg.getStr("exp.factor", "seleccion");
        String[] valores = cfg.getStr("exp.valores",
                cfg.getStr("exp.seleccion", "ruleta,torneo")).split(",");
        String[] gammasStr = cfg.getStr("exp.gammas", "0.0,0.25,0.5,0.75,1.0").split(",");
        String dirResultados = cfg.getStr("exp.dir", "resultados");
        String csvConvergencia = dirResultados + "/convergencia.csv";
        String csvFinal = dirResultados + "/final_fitness.csv";

        System.out.println("=========================================");
        System.out.println("EXPERIMENTO");
        System.out.println("=========================================");
        System.out.println("Corridas por combinacion : " + corridas);
        System.out.println("Factor (etapa) barrido   : " + factor);
        System.out.println("Valores                  : " + String.join(", ", valores));
        System.out.println("Valores de gamma         : " + String.join(", ", gammasStr));
        System.out.println("normalizar               : " + cfg.normalizar());
        System.out.println("estrategia               : " + cfg.estrategia());
        System.out.println("inicializacion           : " + cfg.inicializacion());
        System.out.println("seleccion                : " + cfg.seleccion());
        System.out.println("cruzamiento              : " + cfg.cruzamiento());
        System.out.println("mutacion                 : " + cfg.mutacion());
        System.out.println("busquedaLocal            : " + cfg.busquedaLocal());
        System.out.println("Total corridas           : "
                + (valores.length * gammasStr.length * corridas));
        System.out.println("=========================================");

        Files.createDirectories(Paths.get(dirResultados));

        System.out.println("Cargando catalogo...");
        Catalogo catalogo = new Catalogo();
        catalogo.setRandom(cfg.rnd());
        long tCarga = System.nanoTime();
        catalogo.cargar(cfg.dataDir());
        double segCarga = (System.nanoTime() - tCarga) / 1e9;
        System.out.println("Catalogo cargado: " + catalogo.tamano() + " canciones (" + segCarga + " s)\n");

        try (BufferedWriter convergenciaWriter = new BufferedWriter(new FileWriter(csvConvergencia));
             BufferedWriter finalWriter = new BufferedWriter(new FileWriter(csvFinal));
             BufferedWriter tiemposWriter = new BufferedWriter(new FileWriter(dirResultados + "/tiempos_etapas.csv"))) {

            convergenciaWriter.write("factor,gamma,run,generation,best_fitness\n");
            finalWriter.write("factor,gamma,run,best_fitness,intra,inter,diversidad,time_ms\n");
            // Segundos por etapa de cada corrida (ver Tiempos); carga_catalogo_s se mide una sola vez.
            tiemposWriter.write("factor,gamma,run," + Tiempos.encabezadoCsv() + ",carga_catalogo_s\n");

            long tInicioTotal = System.currentTimeMillis();

            for (String vRaw : valores) {
                String valor = vRaw.trim();
                cfg.set(factor, valor);

                for (String gRaw : gammasStr) {
                    float gamma = Float.parseFloat(gRaw.trim());
                    cfg.set("gamma", gRaw.trim());
                    System.out.println("--- " + factor + "=" + valor + " | gamma=" + gamma + " ---");

                    for (int run = 1; run <= corridas; run++) {
                        AlgoritmoGenetico ag = new AlgoritmoGenetico(catalogo, cfg);
                        ag.setVerbose(false);
                        ag.setGrabarHistoria(true);

                        long t0 = System.currentTimeMillis();
                        Individuo mejor = ag.ejecutar();
                        long tCorrida = System.currentTimeMillis() - t0;
                        float diversidad = ag.diversidadPoblacion();

                        float[] historia = ag.getHistoriaMejorFitness();
                        for (int gen = 0; gen < historia.length; gen++) {
                            convergenciaWriter.write(
                                    valor + "," + gamma + "," + run + "," + gen + "," + historia[gen] + "\n");
                        }

                        finalWriter.write(
                                valor + "," + gamma + "," + run + "," + mejor.getFitness()
                                        + "," + mejor.getIntra() + "," + mejor.getInter()
                                        + "," + diversidad + "," + tCorrida + "\n");

                        tiemposWriter.write(valor + "," + gamma + "," + run + ","
                                + ag.getTiempos().filaCsv() + "," + segCarga + "\n");

                        System.out.println("  Run " + run + "/" + corridas
                                + " - fitness=" + mejor.getFitness()
                                + " | intra=" + mejor.getIntra()
                                + " | inter=" + mejor.getInter()
                                + " | div=" + diversidad
                                + " | " + tCorrida + " ms");
                    }
                    System.out.println();
                }
            }

            long tTotal = System.currentTimeMillis() - tInicioTotal;
            System.out.println("=========================================");
            System.out.println("Experimento terminado en " + tTotal + " ms (" + (tTotal / 1000) + " s)");
            System.out.println("CSVs guardados en: " + dirResultados + "/");
            System.out.println("=========================================");
        }
    }
}
