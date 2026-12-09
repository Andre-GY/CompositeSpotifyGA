import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Experimento FACTORIAL de combinaciones (2 opciones por etapa).
 *
 * Motivacion: los experimentos por etapa dejan todo lo demas fijo en el mejor
 * default, asi que no se puede saber si el merito de "torneo" es del torneo o de
 * la inicializacion greedy que lo acompanaba. La solucion es combinar los DOS
 * mejores de cada factor y correr el factorial completo (2^4 = 16 combinaciones),
 * para luego buscar patrones marginales (greedy vs hibrida, torneo vs ruleta...).
 *
 * Lee la configuracion base de un .properties (todo lo demas queda fijo: baseline
 * generacional, busqueda local OFF, sin normalizar) y barre el producto cartesiano
 * de estas cuatro listas:
 *
 *   comb.inicializaciones = greedy,hibrida
 *   comb.selecciones      = torneo,ruleta
 *   comb.cruzamientos     = unPuntoAleatorio,dosPuntos
 *   comb.mutaciones       = porSimilitud,dual
 *   exp.corridas          = 30
 *   exp.gammas            = 1.0     (donde el fitness discrimina; en gamma=0 el inter satura)
 *   exp.dir               = resultados/combinaciones
 *
 * Salidas (en exp.dir):
 *   combinaciones_final.csv      : inicializacion,seleccion,cruzamiento,mutacion,gamma,run,best_fitness,intra,inter,diversidad,time_ms
 *   combinaciones_convergencia.csv: inicializacion,seleccion,cruzamiento,mutacion,gamma,run,generation,best_fitness
 */
public class ExperimentoCombinaciones {

    public static void main(String[] args) throws IOException {
        String ruta = (args.length > 0) ? args[0] : "config_combinaciones.properties";
        Config cfg;
        if (new File(ruta).exists()) {
            cfg = new Config(ruta);
            System.out.println("Configuracion cargada de: " + ruta);
        } else {
            cfg = new Config();
            System.out.println("Sin archivo de configuracion; usando valores por defecto.");
        }

        int corridas = cfg.getInt("exp.corridas", 30);
        String[] inits  = cfg.getStr("comb.inicializaciones", "greedy,hibrida").split(",");
        String[] sels   = cfg.getStr("comb.selecciones", "torneo,ruleta").split(",");
        String[] cruces = cfg.getStr("comb.cruzamientos", "unPuntoAleatorio,dosPuntos").split(",");
        String[] muts   = cfg.getStr("comb.mutaciones", "porSimilitud,dual").split(",");
        String[] gammasStr = cfg.getStr("exp.gammas", "1.0").split(",");
        String dirResultados = cfg.getStr("exp.dir", "resultados/combinaciones");
        String csvConvergencia = dirResultados + "/combinaciones_convergencia.csv";
        String csvFinal = dirResultados + "/combinaciones_final.csv";

        int totalCombos = inits.length * sels.length * cruces.length * muts.length;

        System.out.println("=========================================");
        System.out.println("EXPERIMENTO DE COMBINACIONES (factorial)");
        System.out.println("=========================================");
        System.out.println("Inicializaciones : " + String.join(", ", inits));
        System.out.println("Selecciones      : " + String.join(", ", sels));
        System.out.println("Cruzamientos     : " + String.join(", ", cruces));
        System.out.println("Mutaciones       : " + String.join(", ", muts));
        System.out.println("Gammas           : " + String.join(", ", gammasStr));
        System.out.println("Corridas/combo/g : " + corridas);
        System.out.println("normalizar       : " + cfg.normalizar());
        System.out.println("estrategia       : " + cfg.estrategia());
        System.out.println("busquedaLocal    : " + cfg.busquedaLocal());
        System.out.println("Combinaciones    : " + totalCombos);
        System.out.println("Total corridas   : "
                + (totalCombos * gammasStr.length * corridas));
        System.out.println("=========================================");

        Files.createDirectories(Paths.get(dirResultados));

        System.out.println("Cargando catalogo...");
        Catalogo catalogo = new Catalogo();
        catalogo.setRandom(cfg.rnd());
        catalogo.cargar(cfg.dataDir());
        System.out.println("Catalogo cargado: " + catalogo.tamano() + " canciones\n");

        try (BufferedWriter convergenciaWriter = new BufferedWriter(new FileWriter(csvConvergencia));
             BufferedWriter finalWriter = new BufferedWriter(new FileWriter(csvFinal))) {

            convergenciaWriter.write("inicializacion,seleccion,cruzamiento,mutacion,gamma,run,generation,best_fitness\n");
            finalWriter.write("inicializacion,seleccion,cruzamiento,mutacion,gamma,run,best_fitness,intra,inter,diversidad,time_ms\n");

            long tInicioTotal = System.currentTimeMillis();
            int comboIdx = 0;

            for (String iniRaw : inits) {
                String ini = iniRaw.trim();
                cfg.set("inicializacion", ini);
                for (String selRaw : sels) {
                    String sel = selRaw.trim();
                    cfg.set("seleccion", sel);
                    for (String cruRaw : cruces) {
                        String cru = cruRaw.trim();
                        cfg.set("cruzamiento", cru);
                        for (String mutRaw : muts) {
                            String mut = mutRaw.trim();
                            cfg.set("mutacion", mut);
                            comboIdx++;

                            for (String gRaw : gammasStr) {
                                float gamma = Float.parseFloat(gRaw.trim());
                                cfg.set("gamma", gRaw.trim());
                                System.out.println("[" + comboIdx + "/" + totalCombos + "] "
                                        + ini + " | " + sel + " | " + cru + " | " + mut
                                        + " | gamma=" + gamma);

                                String prefijo = ini + "," + sel + "," + cru + "," + mut + "," + gamma + ",";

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
                                                prefijo + run + "," + gen + "," + historia[gen] + "\n");
                                    }

                                    finalWriter.write(
                                            prefijo + run + "," + mejor.getFitness()
                                                    + "," + mejor.getIntra() + "," + mejor.getInter()
                                                    + "," + diversidad + "," + tCorrida + "\n");
                                }
                            }
                        }
                    }
                }
            }

            long tTotal = System.currentTimeMillis() - tInicioTotal;
            System.out.println("\n=========================================");
            System.out.println("Experimento terminado en " + tTotal + " ms (" + (tTotal / 1000) + " s)");
            System.out.println("CSVs guardados en: " + dirResultados + "/");
            System.out.println("=========================================");
        }
    }
}
