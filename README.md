# CompositeSpotifyGA

Algoritmos evolutivos para el **Composite Retrieval Problem (CRP)** aplicado a un catálogo de 500 canciones de Spotify.

Proyecto de Título — André Nazar González Yaser, Ingeniería Civil Informática, Pontificia Universidad Católica de Valparaíso.
Profesor guía: Guillermo Cabrera Guerrero. Profesora correferente: Claudia Vasconcellos Gaete.

---

## Índice

1. [El problema que resuelve](#1-el-problema-que-resuelve)
2. [Qué contiene el proyecto](#2-qué-contiene-el-proyecto)
3. [Requisitos](#3-requisitos)
4. [Ejecución rápida en NetBeans](#4-ejecución-rápida-en-netbeans)
5. [Programas ejecutables](#5-programas-ejecutables)
6. [Perfiles de configuración incluidos](#6-perfiles-de-configuración-incluidos)
7. [Parámetros del archivo `.properties`](#7-parámetros-del-archivo-properties)
8. [Cómo leer la salida](#8-cómo-leer-la-salida)
9. [Archivos CSV que generan los experimentos](#9-archivos-csv-que-generan-los-experimentos)
10. [Ejecución desde la consola (sin NetBeans)](#10-ejecución-desde-la-consola-sin-netbeans)
11. [Arquitectura del código](#11-arquitectura-del-código)
12. [Datos de entrada](#12-datos-de-entrada)
13. [Problemas frecuentes](#13-problemas-frecuentes)

---

## 1. El problema que resuelve

Dado un catálogo de canciones, se deben construir **k = 8 paquetes** (*bundles*, listas de reproducción) que cumplan:

| Restricción | Descripción |
|---|---|
| **β** (presupuesto) | Cada paquete dura **como máximo 60 min** (3.600.000 ms). |
| **β_min** (duración mínima) | Cada paquete dura **al menos 50 min** (3.000.000 ms). |
| **α** (complementariedad) | Dentro de un paquete **no se repiten artistas**. |
| Unicidad global | Una canción aparece **en un solo paquete** de toda la solución. |

Se buscan dos objetivos, ambos a **maximizar**, medidos con la similitud de Jaccard `s(u,v)` entre canciones:

- **intra (cohesión):** suma, en cada paquete, de las similitudes entre todos los pares de canciones del paquete. Paquetes con canciones parecidas.
- **inter (diversidad):** para cada par de paquetes, `1 − (similitud máxima entre una canción de uno y una del otro)`, sumado sobre los 28 pares de paquetes. Paquetes distintos entre sí.

El proyecto implementa dos enfoques:

- **AG mono-objetivo:** combina ambos objetivos en un solo valor, `fitness = γ·intra + (1−γ)·inter`, con `γ ∈ [0,1]`.
- **NSGA-II (multiobjetivo):** optimiza intra e inter por separado y entrega un **frente de Pareto** de soluciones no dominadas. Es el modelo final del proyecto (variante con inicialización por densidad).

## 2. Qué contiene el proyecto

```
CompositeSpotifyGA/
├── src/                              Código fuente Java (21 clases, paquete por defecto)
├── nbproject/                        Configuración del proyecto NetBeans (Ant)
├── build.xml, manifest.mf            Script de compilación de NetBeans
├── track_album.txt                   Datos de la instancia de 500 canciones
├── track_artist.txt                    (ver sección 12)
├── track_duration.txt
├── jaccard_similarity.txt
├── config.properties                 AG mono-objetivo, configuración base
├── config_mono_mejor.properties      AG mono-objetivo, mejor combinación (memético)
├── config_nsga2.properties           NSGA-II puro
├── config_nsga2_genetico.properties  NSGA-II genético
├── config_nsga2_memetico.properties  NSGA-II memético
├── config_nsga2_densidad.properties  NSGA-II con inicialización por densidad (MODELO FINAL)
├── config_combinaciones.properties   Estudio factorial de combinaciones (mono-objetivo)
├── config_max_intra.properties       Optimizador dedicado de máxima cohesión
└── README.md                         Este archivo
```

No se necesita ninguna biblioteca externa: solo el JDK. Las carpetas `build/`, `dist/` y `resultados/` se crean solas al compilar o al correr los experimentos.

## 3. Requisitos

- **JDK 17 o superior** (el proyecto está configurado con `javac.source=17` y `javac.target=17`; se probó compilando y ejecutando con JDK 25).
- **Apache NetBeans** (probado con NetBeans 29). También se puede compilar y correr desde la consola con `javac`/`java` (sección 10).
- Memoria: con la instancia de 500 canciones basta la configuración por defecto de Java (< 1 GB).

## 4. Ejecución rápida en NetBeans

1. **Abrir:** `File → Open Project…` y seleccionar la carpeta `CompositeSpotifyGA`. NetBeans la reconoce como proyecto Java (ícono de taza de café).
2. **Plataforma Java:** si NetBeans avisa de un problema de plataforma, clic derecho sobre el proyecto → `Resolve Project Problems…` (o `Properties → Libraries → Java Platform`) y elegir un JDK instalado de versión 17 o superior.
3. **Compilar:** clic derecho sobre el proyecto → `Clean and Build` (Shift+F11).
4. **Ejecutar:** `Run Project` (F6).

El proyecto ya viene configurado para ejecutar el **modelo final**: clase principal `MainNSGA2` con el argumento `config_nsga2_densidad.properties`. Una corrida tarda alrededor de **1 a 2 minutos** (unos 90 segundos en el equipo de desarrollo) y termina mostrando el frente de Pareto (alrededor de 100 soluciones), su hipervolumen y la verificación de factibilidad de cada solución:

```
RESUMEN: 100 de 100 soluciones del frente son factibles
```

### Cambiar qué se ejecuta

Clic derecho sobre el proyecto → `Properties` → categoría `Run`:

- **Main Class:** la clase a ejecutar (`Main`, `MainNSGA2`, `Experimento`, `ExperimentoNSGA2`, `ExperimentoCombinaciones` o `MaxIntra`; ver sección 5).
- **Arguments:** el nombre del perfil `.properties` a usar (ej. `config_mono_mejor.properties`).
- **Working Directory:** dejar vacío (= carpeta del proyecto, donde están los datos y los perfiles).

Ejemplos:

| Para ejecutar… | Main Class | Arguments |
|---|---|---|
| Modelo final (NSGA-II con densidad), una corrida | `MainNSGA2` | `config_nsga2_densidad.properties` |
| NSGA-II puro, una corrida | `MainNSGA2` | `config_nsga2.properties` |
| AG mono-objetivo base, una corrida | `Main` | `config.properties` |
| Mejor AG mono-objetivo, una corrida | `Main` | `config_mono_mejor.properties` |
| 30 corridas del modelo final (experimento) | `ExperimentoNSGA2` | `config_nsga2_densidad.properties` |

Alternativa sin cambiar la clase principal: clic derecho sobre el archivo `.java` en el panel *Projects* → `Run File` (Shift+F6). Usa el mismo campo *Arguments*.

La salida aparece en la ventana **Output** de NetBeans.

## 5. Programas ejecutables

Todas las clases reciben como único argumento la ruta de un perfil `.properties`. Si no se entrega argumento, usan el perfil indicado en la tabla; si ese archivo no existe, usan los valores por defecto (configuración base).

| Clase | Qué hace | Perfil por defecto | Escribe archivos |
|---|---|---|---|
| `Main` | **Una corrida** del AG mono-objetivo. Imprime la mejor solución (fitness, intra, inter, canciones de cada paquete), el tiempo por etapa y la verificación de factibilidad. | `config.properties` | No |
| `MainNSGA2` | **Una corrida** de NSGA-II. Imprime el frente de Pareto (intra, inter de cada solución), el hipervolumen, el tiempo por etapa y la verificación de factibilidad de todo el frente. | `config_nsga2.properties` | Solo si se define `frente.salida` |
| `Experimento` | Repite el AG mono-objetivo `exp.corridas` veces para cada valor de un operador (`exp.factor` / `exp.valores`) y cada `γ` de `exp.gammas`. | `config.properties` | CSV en `exp.dir` |
| `ExperimentoNSGA2` | Repite NSGA-II `exp.corridas` veces y guarda frentes, hipervolumen y convergencia. | `config_nsga2.properties` | CSV en `exp.dir` |
| `ExperimentoCombinaciones` | Estudio factorial: corre todas las combinaciones de inicialización × selección × cruzamiento × mutación indicadas en las listas `comb.*`. | `config_combinaciones.properties` | CSV en `exp.dir` |
| `MaxIntra` | Heurística dedicada (construcción por densidad + búsqueda local) que estima cuánta cohesión se puede alcanzar. No es un algoritmo evolutivo. | `config_max_intra.properties` | CSV en `exp.dir` |

Tiempos aproximados con 500 canciones (una corrida): AG mono-objetivo base, ~5 s; mejor AG mono-objetivo (población 100, con búsqueda local), ~1 min; NSGA-II puro, ~10–30 s; NSGA-II memético o con densidad, 1–2 min. Los experimentos de 30 corridas tardan del orden de 30 corridas × ese tiempo.

## 6. Perfiles de configuración incluidos

Todos usan β = 60 min, β_min = 50 min, k = 8 y la instancia de 500 canciones (`MaxIntra` no aplica β_min como regla, pero llena cada paquete hasta casi 60 min, por lo que sus soluciones también la cumplen).

| Perfil | Enfoque | Configuración |
|---|---|---|
| `config.properties` | Mono-objetivo, **base** | Población 20 × 500 generaciones, inicialización aleatoria, torneo binario, cruzamiento de un punto aleatorio, mutación por ítem (p = 0,1), generacional con elitismo, sin búsqueda local, γ = 0,5, semilla 42. Con `Experimento`, compara ruleta y torneo en 5 valores de γ. |
| `config_mono_mejor.properties` | Mono-objetivo, **mejor combinación** (memético) | Población 100 × 500, inicialización greedy, torneo, cruzamiento de dos puntos, mutación dual (p = 0,2), búsqueda local, γ = 1. |
| `config_nsga2.properties` | NSGA-II **puro** | Población 100 × 500, inicialización aleatoria, mutación por ítem, sin búsqueda local. |
| `config_nsga2_genetico.properties` | NSGA-II **genético** | Inicialización híbrida (30 % greedy), mutación por similitud (p = 0,2), sin búsqueda local. |
| `config_nsga2_memetico.properties` | NSGA-II **memético** | Igual que el genético, más búsqueda local por dominancia. |
| `config_nsga2_densidad.properties` | NSGA-II con **densidad** (**modelo final**) | 50 % de la población inicial por densidad y 50 % aleatoria, mutación por similitud, búsqueda local por dominancia. |
| `config_combinaciones.properties` | Factorial mono-objetivo | 2 inicializaciones × 2 selecciones × 2 cruzamientos × 2 mutaciones = 16 combinaciones, 30 corridas, γ = 1. |
| `config_max_intra.properties` | Heurística de máxima cohesión | 100 reinicios de `MaxIntra`. |

Para probar otra variante basta copiar un perfil, cambiar valores y pasarlo como argumento: **no hay que recompilar**.

## 7. Parámetros del archivo `.properties`

Formato `clave = valor`; las líneas que empiezan con `#` son comentarios. Una clave ausente toma su valor por defecto.

### Problema e instancia

| Clave | Por defecto | Descripción |
|---|---|---|
| `dataDir` | `.` | Carpeta con los 4 archivos de datos. `.` = la carpeta del proyecto (500 canciones). |
| `kBundles` | `8` | Número de paquetes por solución. |
| `presupuestoMax` | `3600000` | β: duración máxima de un paquete, en ms. |
| `duracionMinBundle` | `3000000` | β_min: duración mínima de un paquete, en ms. `0` la desactiva. |
| `minCancionesBundle` | `1` | Mínimo de canciones por paquete (ningún paquete queda vacío). |
| `gamma` | `0.5` | Peso de la cohesión en el fitness mono-objetivo. NSGA-II lo ignora. |
| `normalizar` | `false` | `false`: intra e inter como sumas crudas. `true`: promedios por par, en [0,1]. |
| `semilla` | `-1` | Semilla del generador aleatorio. Un valor ≥ 0 hace la corrida reproducible; `-1` o vacío = distinta en cada ejecución. |

### Evolución y operadores

| Clave | Por defecto | Valores posibles |
|---|---|---|
| `poblacion` | `20` | Tamaño de la población. |
| `generaciones` | `500` | Número de generaciones. |
| `inicializacion` | `aleatoria` | `aleatoria` · `greedy` · `hibrida` · `densidad` · `densidadHibrida` |
| `greedyPorcentaje` | `0.3` | Fracción de la población creada con greedy (`hibrida`) o por densidad (`densidadHibrida`); el resto, aleatoria. |
| `seleccion` | `torneo` | `torneo` · `ruleta` · `aleatorio` (solo mono-objetivo; NSGA-II usa siempre torneo aglomerado). |
| `torneoTam` | `2` | Participantes por torneo. |
| `cruzamiento` | `unPuntoAleatorio` | `unPuntoAleatorio` · `unPuntoFijo` · `dosPuntos` |
| `probCruzamiento` | `0.8` | Probabilidad de cruzar una pareja de padres. |
| `mutacion` | `porItem` | `porItem` · `porSimilitud` · `porSwap` · `dual` |
| `probMutacion` | `0.1` | Con `porItem`: probabilidad por canción. Con las demás: probabilidad por hijo. |
| `estrategia` | `generacional` | `generacional` · `estacionario` (solo mono-objetivo). |
| `elitismo` | `true` | Conserva la mejor solución entre generaciones (estrategia generacional). |
| `reemplazo` | `crowding` | `crowding` · `peor` (solo con `estrategia = estacionario`). |
| `crowdingFactor` | `5` | Individuos comparados en el reemplazo por *crowding*. |
| `busquedaLocal` | `false` | `true` activa la búsqueda local sobre cada hijo (algoritmo **memético**). |
| `iteracionesBL` | `5` | Movimientos que intenta la búsqueda local por hijo. |

Qué hace cada opción:

- **Inicialización.** `aleatoria`: llena cada paquete con canciones al azar que cumplan las restricciones. `greedy`: parte de una canción al azar y agrega, entre 20 candidatas al azar, la de mayor similitud con el paquete. `densidad`: parte de la canción con el mejor vecino entre 15 candidatas y luego recorre **todo** el catálogo agregando la canción que maximiza `(similitud aportada + 0,01) / duración`, hasta que no cabe ninguna más (paquetes con muchas canciones cortas y parecidas). `hibrida` y `densidadHibrida` mezclan greedy o densidad con aleatoria.
- **Selección.** `torneo`: gana el mejor de `torneoTam` individuos al azar. `ruleta`: probabilidad proporcional al fitness. `aleatorio`: sin presión selectiva (solo como referencia).
- **Cruzamiento** (a nivel de paquetes): los hijos reciben paquetes completos de cada padre según uno o dos puntos de corte. Las canciones que ya usa otro paquete se descartan, así que los hijos siempre son factibles.
- **Mutación.** `porItem`: cada canción se reemplaza, con probabilidad `probMutacion`, por otra válida al azar. `porSimilitud`: quita la canción menos afín de un paquete y la cambia por la candidata que más similitud aporta. `porSwap`: intercambia canciones afines entre dos paquetes. `dual`: elige al 50 % entre `porSimilitud` y `porSwap`.
- **Búsqueda local** (*hill climbing*). Quita una canción al azar y prueba 5 candidatas, quedándose con la que más similitud aporta al paquete. En el mono-objetivo el cambio se acepta solo si mejora el fitness; en NSGA-II se revierte solo si la solución anterior lo **domina** (empeora en un objetivo sin mejorar el otro).
- **Reparación.** Después de inicializar, mutar y aplicar la búsqueda local, todo paquete que dure menos de β_min se completa con canciones factibles al azar. Como la canción más larga del catálogo dura menos de 10 min (= β − β_min), siempre cabe una más.

### Claves de los experimentos

| Clave | Usada por | Descripción |
|---|---|---|
| `exp.corridas` | todas las clases `Experimento*` y `MaxIntra` | Corridas independientes por configuración. |
| `exp.dir` | ídem | Carpeta donde se escriben los CSV (se crea si no existe). |
| `exp.factor`, `exp.valores` | `Experimento` | Parámetro que se varía y sus valores separados por coma (ej. `exp.factor = mutacion`, `exp.valores = porItem,porSimilitud,dual`). |
| `exp.gammas` | `Experimento`, `ExperimentoCombinaciones` | Valores de γ separados por coma. |
| `comb.inicializaciones`, `comb.selecciones`, `comb.cruzamientos`, `comb.mutaciones` | `ExperimentoCombinaciones` | Listas cuyo producto cartesiano forma el factorial. |
| `hv.refIntra`, `hv.refInter` | NSGA-II | Punto de referencia del hipervolumen (por defecto (0, 0)). |
| `frente.salida` | `MainNSGA2` | Si se define, exporta las soluciones del frente final a ese CSV (`sol,intra,inter,bundle,track_id`). |

## 8. Cómo leer la salida

### `Main` (mono-objetivo)

1. `Configuracion cargada de: …` y la lista de parámetros usados.
2. `RESULTADO FINAL`: fitness, intra, inter y tiempo total.
3. `TIEMPO POR ETAPA`: segundos acumulados en inicialización, selección, cruzamiento, mutación, reparación, evaluación, búsqueda local, reemplazo, etc.
4. Las canciones de cada paquete (identificador, artista y duración).
5. `VERIFICACION DE FACTIBILIDAD` (ver abajo) y el veredicto `RESULTADO: SOLUCION FACTIBLE`.

Valores de referencia con `config.properties` (semilla 42): fitness ≈ 21,4, intra ≈ 18,0, inter ≈ 24,9.

### `MainNSGA2` (multiobjetivo)

1. Parámetros, número de soluciones no dominadas, **hipervolumen** y tiempo total.
2. `TIEMPO POR ETAPA`.
3. Tabla del frente ordenada por intra (`#`, `intra`, `inter`).
4. `FACTIBILIDAD DEL FRENTE DE PARETO`: una fila por solución con la duración mínima y máxima de sus paquetes, el mínimo de canciones y si es factible; el detalle completo de los dos extremos y de una solución intermedia; y el cierre `RESUMEN: N de N soluciones del frente son factibles`.

Valores de referencia con `config_nsga2_densidad.properties`: hipervolumen ≈ 2350 (media de 30 corridas); en cada corrida, la solución de mayor cohesión llega a intra ≈ 83–88 y la de mayor diversidad a inter ≈ 27,6. Como este perfil no fija la semilla, cada corrida da cifras algo distintas.

### Verificación de factibilidad

Se hace de forma **independiente** del algoritmo: recalcula todo a partir de las listas de canciones de cada paquete, sin usar los acumuladores internos.

| Regla | Qué comprueba |
|---|---|
| R1 | Hay exactamente `kBundles` paquetes. |
| R2 | Cada paquete dura al menos β_min y tiene al menos `minCancionesBundle` canciones. |
| R3 | Cada paquete dura como máximo β. |
| R4 | α: ningún artista se repite dentro de un paquete. |
| R5 | Ninguna canción se repite (ni dentro de un paquete ni entre paquetes). |
| R6 | Todas las canciones pertenecen al catálogo. |
| R7 | Intra, inter y fitness recalculados coinciden con los que reporta el algoritmo. |

## 9. Archivos CSV que generan los experimentos

Se escriben en la carpeta `exp.dir` (relativa a la carpeta del proyecto).

| Clase | Archivo | Columnas |
|---|---|---|
| `Experimento` | `final_fitness.csv` | `factor, gamma, run, best_fitness, intra, inter, diversidad, time_ms` |
| | `convergencia.csv` | `factor, gamma, run, generation, best_fitness` |
| | `tiempos_etapas.csv` | `factor, gamma, run` + segundos por etapa |
| `ExperimentoNSGA2` | `nsga2_frente.csv` | `run, sol_idx, intra, inter` (todas las soluciones del frente final de cada corrida) |
| | `nsga2_metricas.csv` | `run, hypervolume, tamano_frente, time_ms` |
| | `nsga2_convergencia.csv` | `run, generation, hypervolume` |
| | `tiempos_etapas.csv` | `run` + segundos por etapa |
| `ExperimentoCombinaciones` | `combinaciones_final.csv` | `inicializacion, seleccion, cruzamiento, mutacion, gamma, run, best_fitness, intra, inter, diversidad, time_ms` |
| | `combinaciones_convergencia.csv` | `inicializacion, seleccion, cruzamiento, mutacion, gamma, run, generation, best_fitness` |
| `MaxIntra` | `max_intra.csv` | `run, intra, inter, total_canciones, time_ms` |

`diversidad` es la diversidad de la población final: promedio de la distancia de Jaccard entre todos los pares de soluciones (0 = población colapsada, cercano a 1 = soluciones muy distintas). Es distinta del objetivo inter, que mide la diferencia entre los paquetes de una misma solución. Las columnas de tiempo por etapa son `carga_datos_s, inicializacion_s, seleccion_s, cruzamiento_s, mutacion_s, reparacion_s, evaluacion_s, busqueda_local_s, reemplazo_s, metricas_s, total_s, carga_catalogo_s`.

## 10. Ejecución desde la consola (sin NetBeans)

Desde la carpeta del proyecto (los datos y perfiles se buscan en la carpeta actual):

```bash
# Compilar
javac -encoding UTF-8 -d build/classes src/*.java

# Una corrida del modelo final
java -cp build/classes MainNSGA2 config_nsga2_densidad.properties

# Una corrida del AG mono-objetivo base
java -cp build/classes Main config.properties

# 30 corridas del modelo final (CSV en resultados/nsga2_densidad/)
java -cp build/classes ExperimentoNSGA2 config_nsga2_densidad.properties
```

Si ya se compiló con NetBeans (`Clean and Build`), también existe `dist/CompositeSpotifyGA.jar`:

```bash
java -cp dist/CompositeSpotifyGA.jar MainNSGA2 config_nsga2_densidad.properties
```

## 11. Arquitectura del código

Todas las clases están en el paquete por defecto, dentro de `src/`.

### Modelo del problema

| Clase | Responsabilidad |
|---|---|
| `Cancion` | Una canción: identificador, artista, duración y su tabla de similitudes de Jaccard con las demás (`getSimilitud`; la similitud de una canción consigo misma es 1). |
| `Catalogo` | Carga los 4 archivos de datos desde `dataDir` y entrega las canciones (por índice, por id o al azar). |
| `Bundle` | Un paquete: lista de canciones, duración acumulada y artistas presentes. `cabe(c)` comprueba β; `contieneArtista` comprueba α; `cohesionIntra()` suma las similitudes de sus pares. |
| `Individuo` | Una solución: `kBundles` paquetes más el conjunto global de canciones usadas (unicidad). Contiene las inicializaciones (`inicializarAleatorio`, `inicializarGreedy`, `inicializarDensidad`), la reparación de β_min (`reparar`) y la evaluación de intra, inter y fitness (`evaluarFitness`). `agregar` solo acepta una canción si respeta β, α y la unicidad, por lo que toda solución es factible por construcción. |
| `Config` | Lee el `.properties`, entrega cada parámetro con su valor por defecto y crea el generador aleatorio (con semilla si se indica). |

### Operadores

| Clase | Responsabilidad |
|---|---|
| `Seleccion` | Selección de padres del mono-objetivo: torneo, ruleta o aleatoria. |
| `Cruzamiento` | Cruzamiento por paquetes: un punto fijo (k/2), un punto aleatorio o dos puntos. |
| `Mutacion` | Mutaciones por ítem, por similitud, por *swap* entre paquetes y dual. |
| `BusquedaLocal` | `hillClimbing` (acepta si mejora el fitness, mono-objetivo) y `hillClimbingDominancia` (revierte solo si la solución anterior domina, NSGA-II). |

### Algoritmos

| Clase | Responsabilidad |
|---|---|
| `AlgoritmoGenetico` | AG mono-objetivo. Generacional: en cada generación arma una población nueva con selección → cruzamiento → mutación (→ búsqueda local) → reparación, conservando la mejor solución (elitismo). Estacionario: 2 hijos por generación que reemplazan por *crowding* o al peor. |
| `NSGA2` | NSGA-II (Deb et al., 2002) elitista (μ + λ): genera N hijos por torneo aglomerado, cruzamiento, mutación, búsqueda local por dominancia y reparación; une padres e hijos (2N), los ordena en frentes no dominados y llena la nueva población frente por frente, desempatando por distancia de aglomeración. Devuelve el primer frente. |
| `FrenteNoDominado` | Dominancia de Pareto, ordenamiento rápido en frentes (*fast non-dominated sort*) y distancia de aglomeración (*crowding distance*). |
| `SeleccionNSGA2` | Torneo binario con el operador de comparación aglomerada (menor rango; a igual rango, mayor distancia de aglomeración). |
| `Metricas` | Hipervolumen en 2 dimensiones de un frente respecto de un punto de referencia. |
| `MaxIntra` | Heurística independiente de máxima cohesión: construcción por densidad + búsqueda local (reemplazo, división y relleno de paquetes), con reinicios. |
| `Tiempos` | Cronómetro por etapa del algoritmo (solo mide, no altera los resultados). |

### Programas (`main`)

`Main`, `MainNSGA2`, `Experimento`, `ExperimentoNSGA2`, `ExperimentoCombinaciones` y `MaxIntra` (sección 5). `Main.verificarFactibilidad` y `MainNSGA2.verificarFrente` implementan la verificación R1–R7.

### Flujo de una corrida de NSGA-II con densidad

```
Catalogo.cargar ─► Población inicial (50 % densidad + 50 % aleatoria) ─► reparar β_min ─► evaluar intra/inter
      │
      └─► repetir 500 generaciones:
            torneo aglomerado ─► cruzamiento ─► mutación por similitud ─► búsqueda local por dominancia ─► reparar
            padres ∪ hijos ─► frentes no dominados + distancia de aglomeración ─► nueva población (100)
      │
      └─► primer frente = frente de Pareto ─► hipervolumen ─► verificación de factibilidad
```

## 12. Datos de entrada

La instancia de 500 canciones está en la carpeta del proyecto, en 4 archivos de texto separados por espacios (identificadores de Spotify):

| Archivo | Formato | Uso |
|---|---|---|
| `track_album.txt` | `track_id album_id` | Define la lista de canciones del catálogo. |
| `track_artist.txt` | `track_id artist_id` | Artista de cada canción (restricción α). |
| `track_duration.txt` | `track_id duracion_ms` | Duración de cada canción (β y β_min). |
| `jaccard_similarity.txt` | `track_id_1 track_id_2 similitud` | Similitud de Jaccard entre pares de canciones (valor en [0,1]). Los pares ausentes se consideran con similitud 0. |

Para usar otra instancia, basta poner esos 4 archivos (con los mismos nombres y formato) en una carpeta y apuntar `dataDir` a ella.

## 13. Problemas frecuentes

- **`FileNotFoundException: track_album.txt`**: el programa no se está ejecutando desde la carpeta del proyecto. En NetBeans, dejar vacío `Properties → Run → Working Directory`; en consola, hacer `cd` a la carpeta del proyecto antes de `java`.
- **`Sin archivo de configuracion (…); usando valores por defecto`**: el nombre del perfil en *Arguments* está mal escrito o el archivo no está en la carpeta del proyecto. El programa corre igual, pero con la configuración base.
- **`invalid source release: 17` / `release version 17 not supported`**: el JDK configurado es anterior a 17. Instalar un JDK 17 o superior y elegirlo en `Properties → Libraries → Java Platform`.
- **Aviso `location of system modules is not set in conjunction with -source 17`** al compilar con un JDK más nuevo que 17: es solo una advertencia de `javac` y no impide compilar ni ejecutar.
- **Los resultados cambian de una corrida a otra**: es esperable en un algoritmo estocástico. Para repetir exactamente una corrida, fijar `semilla` en el perfil (ej. `semilla = 42`).
- **La salida se corta o NetBeans va lento**: la tabla del frente y la verificación de factibilidad imprimen varios cientos de líneas; la ventana *Output* de NetBeans las muestra completas si se desplaza hacia arriba.
