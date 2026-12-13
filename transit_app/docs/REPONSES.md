# Réponses écrites

## Q1. La plus longue attente — *concurrence : `AtomicLong`*

**Membre :** David Martinez

**Code :** `metrics/Metrics` (`// FAIT Q1`), `engine/Snapshot`, `ui/StudentPanel`,
test dans `metrics/MetricsRaceTest`.

### Réponse

Le record est gardé dans un `AtomicLong longestWaitTicks`. Chaque montée, en bus ou en Uber, appelle
`recordBoarding`, qui fait `longestWaitTicks.accumulateAndGet(waitTicks, Math::max)`. Avec un simple
`long`, deux threads perdent le record ainsi : le record vaut 10 ; A (attente 50) et B (attente 30)
lisent 10 en même temps ; A voit 50 > 10 et écrit 50 ; B voit 30 > 10 et écrit 30 par-dessus.
Le record redescend à 30 et le 50 est perdu. `accumulateAndGet` est une boucle de `compareAndSet`,
comme `Bus.tryBoard` : il lit le record, calcule `max(record, attente)`, puis n'écrit que si le record
n'a pas changé depuis la lecture. Sinon, il relit et recommence. Lire, comparer et écrire forment
donc une seule étape atomique, sans `synchronized`. Un `LongAdder` ne convient pas : il ne sait
qu'additionner, et il répartit sa valeur sur plusieurs cellules. Il n'a donc pas une valeur unique
à comparer et à remplacer. **Complexité :** O(1) en mémoire (un seul `long`) et O(1) en temps par
montée. Sous forte concurrence, un thread peut refaire quelques essais, mais à chaque échec un autre
thread a réussi, donc le calcul avance toujours (pas de blocage).
**Alternative :** `synchronized` serait correct, mais il bloquerait tous les threads clients à chaque
montée. `LongAccumulator(Math::max, 0)` marcherait aussi et serait plus rapide sous très forte
contention, mais `AtomicLong` suffit ici et `get()` lit directement la valeur exacte.

### Test (`MetricsRaceTest`)

- **`theLongestWaitIsNeverLost`** : 8 threads enregistrent des attentes croissantes en même temps,
  dont une seule vaut 999 999. Sur 100 rondes, le record vaut exactement 999 999 à chaque fois.
  Le test échoue avec le piège `if (wait > record.get()) record.set(wait)`.
- **`theLongestWaitStartsAtZeroAndNeverGoesDown`** (cas limite) : le record vaut 0 avant la
  première montée et ne redescend pas après des attentes plus petites (5 min, puis 1, puis 0).

## Q9. Interroger la ville en SQL — *JDBC : `SELECT`, `JOIN`, `GROUP BY`, `ORDER BY`*

**Membre :** David Martinez

**Code :** `map/CityReport`, appelé dans `Main` (`// FAIT Q9`) juste après `MapStore.loadOrGenerate`.
Résultat affiché dans la console au démarrage. Test dans `map/CityReportTest`.

### Réponse

Deux requêtes sont exécutées une seule fois, au démarrage. Chaque ligne du `ResultSet` devient un
`record` (`LineStops`, `LineLength`). **La jointure :** `bus_line_nodes` ne contient que des numéros de
nœuds (`line`, `seq`, `node`). Le type du nœud (`INTERSECTION` ou `ROAD_POINT`) est seulement dans la
table `nodes`. Il faut donc relier `bus_line_nodes.node` à `nodes.id` pour garder seulement les
intersections, c'est-à-dire les arrêts. **Le `GROUP BY line`** regroupe les rangées de chaque ligne de bus,
et `COUNT(*)` les compte dans chaque groupe. On obtient une rangée par ligne. `ORDER BY … DESC` trie le
résultat. Pour la ligne la plus longue, `LIMIT 1` garde seulement la première rangée.
**Pourquoi en SQL :** la base fait le compte, le tri et la limite là où sont les données. Java reçoit
seulement le résultat (une rangée par ligne, ou une seule rangée), et non tous les nœuds de toutes les
lignes. On n'a pas besoin de recoder le regroupement avec une `Map`, et la requête se lit comme la question.
**Complexité :** avec N rangées dans `bus_line_nodes` et L lignes, la jointure se fait par la clé
primaire `nodes.id` (O(log n) par rangée). Le temps est donc O(N log n), plus O(L log L) pour le tri.
En mémoire Java, c'est O(L) : un `record` par ligne.

### Test (`CityReportTest`)

- **`crossCityHasThreeAndFourStops`** : la ville `TestMaps.cross()` est enregistrée dans une base
  temporaire (`@TempDir`). La ligne 7 a 4 arrêts et la ligne 5 en a 3 (son nœud 1 est un `ROAD_POINT`).
  Le tri `DESC` place la ligne 7 en premier.
- **`sqlStopsMatchJavaStopsOnTheDefaultCity`** : sur la ville du scénario par défaut, les arrêts
  comptés en SQL sont égaux à ceux comptés en Java avec `line.nodeIds()` filtrés par `map.isStop`.
  La plus longue ligne en SQL a le même nombre de nœuds qu'en Java.
- **`noBusLineGivesNoLongestLine`** (cas limite) : sans ligne de bus, la première requête renvoie une
  liste vide et la seconde renvoie `Optional.empty()`.
