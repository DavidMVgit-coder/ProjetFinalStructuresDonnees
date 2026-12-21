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

## Q2. Les clients par ligne — Comptage avec une `HashMap`

**Membre** — Michael (2591398-MichMV)

**Code** — `engine/Snapshot` et `ui/StudentPanel` (`// FAIT Q2`).

### Réponse

Dans `Snapshot.capture`, le moteur parcourt les clients une seule fois et compte uniquement ceux
qui attendent un bus. La `HashMap` associe chaque numéro de ligne au nombre de clients en attente.
Pour chaque client concerné, `merge` crée un compteur à 1 ou l’incrémente en O(1) en moyenne.
Pour *n* clients et *k* lignes avec au moins un client en attente, le comptage prend donc
**O(n) en moyenne** et utilise **O(k) de mémoire**. `Map.copyOf` rend le résultat immuable.
Une `TreeMap` garderait les numéros triés pendant le comptage, au coût de O(log k) par mise à jour.
Avec la `HashMap`, on réserve le tri aux *k* lignes à afficher. À chaque rafraîchissement,
`StudentPanel` construit une `TreeMap` en O(k log k), puis la parcourt en O(k) par numéro croissant.

## Q3. Le taux d'occupation des bus — structure : parcours de `List`, agrégation

**Membre** — Tomas Fournier (Tomas-Fournier)

**Code** — `engine/Snapshot` (`// FAIT Q3`) et `ui/StudentPanel` (`// FAIT Q3`).

### Réponse

Le calcul se fait dans `Snapshot.capture` au lieu de l'interface graphique `StudentPanel`, parce que
`Snapshot.capture` à la responsabilité de traiter les données envoyés par `Simulation` pour créer et 
envoyer de l'information, tandis que `StudentPanel` à pour fonction de seulement afficher les informations
qu'il reçoie. Le calcul traite des données provenant de la simulation, alors `Snapshot.capture` convient
mieux comme emplacement que `StudentPanel`. La « somme des passagers ÷ somme des places » est effectuer à 
la place de la « moyenne des taux de chaque bus », parce qu'une division est une opération plus couteuse en 
terme de temps et de mémoire qu'une addition et la première méthode demande seulement **1** division, tandis 
que la deuxième méthode demande **n + 1** divisions où **n** est le nombre de bus.

## Q6. Premier arrivé, premier servi — File FIFO avec une `ArrayDeque`

**Membre** — Michael (2591398-MichMV)

**Code** — `agent/UberRequests` (`// FAIT Q6`), `agent/Uber`, `engine/Simulation` et `settings`.

### Réponse

À chaque tick, `UberRequests` reconstruit la file FIFO pour écarter les demandes déjà réservées.
Le moteur trie les *n* demandes ouvertes par début d’attente (`waitingSince`) et les ajoute en fin
de file avec `addLast`. Après le filtrage, cette préparation commune coûte O(n log n) au pire et O(n) en mémoire.
Chaque Uber libre retire la première demande avec `pollFirst` en O(1) et utilise O(1) de mémoire supplémentaire.
`claimOldest` synchronise le retrait et la réservation avec `tryClaim`. Si une demande est déjà prise,
l’Uber passe à la suivante, ce qui peut coûter O(n) au pire. Avec `nearest`, la stratégie par défaut,
chaque Uber libre trie les demandes par distance en O(n log n) au pire et utilise O(n) de mémoire.

### Comparaison après 10 h simulées

Pour chaque stratégie, les trois simulations de `flotte-uber` utilisent la graine 42 et 5 Uber.
Le tableau donne la moyenne des trois relevés à 16 h, après 6 000 ticks depuis 6 h.

| Stratégie | Attente moyenne avant la montée (bus et Uber) | Attente moyenne dans la file Uber à 16 h | Plus longue attente dans la file Uber à 16 h |
|---|---:|---:|---:|
| `nearest` | 51,1 min | 211,2 min | 543,6 min |
| `fifo` | 54,6 min | 231,7 min | 437,5 min |

Sur ces essais, FIFO réduit de 106,1 minutes l’attente du client le plus ancien de la file Uber,
mais augmente de 3,5 minutes l’attente moyenne avant la montée. La priorité aux demandes les plus
anciennes peut obliger un Uber à rouler plus loin pour aller chercher son prochain client.

### Test individuel (`agent/UberRequestsTest`)

- **`fifoClaimsThreeCustomersInArrivalOrderEvenWhenTheListIsShuffled`** — Même si la liste est mélangée, `claimOldest()` réserve les trois clients dans leur ordre d'arrivée.
- **Cas limite** — Après les trois réservations, la file est vide et le quatrième appel à `claimOldest()` renvoie `null`.

## Q8. Les clients qui abandonnent — structure : `PriorityQueue` par échéance

**Membre** — Tomas Fournier (Tomas-Fournier)

**Code** — `engine/Snapshot` (`// FAIT Q8`), `ui/StudentPanel` (`// FAIT Q8`), `agent/Customer`,
              `engine/CustomerSpawner`, `engine/Simulation`, `metrics/Metrics`, `settings/Settings`, 
              `resources/simulation.properties`.

### Réponse

La complexité par tick avec la file de priorité est de **O(k)** où **k** est le nombre de clients 
attendant un bus ou une assignation à un *Uber* qui ont atteint ou dépassé le nombre de minutes 
d'attentes limite. La complexité par tick pour un parcours de tous les clients de **O(n)** où **n** 
est le nombre total de clients. Lorsqu'un client monte avant son échéance d'attente, il est retiré 
de la liste de priorité quand il arrive à la fin de celle-ci lors de la mise à jour des clients qui 
ont dépassé la limite d'attente.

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

## Q11. Le journal des événements

**Membre** — Michael (2591398-MichMV)

**Code** — `engine/Event`, `engine/EventLog`, `agent/Customer`, `engine/Simulation`, `engine/Snapshot`,
`ui/StudentPanel` et `ui/DashboardPanel`.

### Réponse

Les clients publient leurs montées, correspondances et arrivées en parallèle dans une `ConcurrentLinkedQueue`.
Au bilan, le moteur appelle `drain()` et retire les événements avec `poll()` jusqu’à ce que la file soit vide.
Il ajoute chaque événement en tête de l’`ArrayDeque` et retire le plus ancien dès que la taille dépasse dix.
Seul le moteur accède à cette structure. L’interface lit une copie immuable dans le `Snapshot`, ce qui
permet de garder l’`ArrayDeque` sans synchronisation. Pour *n* événements en attente, la file occupe
O(n) de mémoire et le traitement du lot prend O(n) en temps. L’historique reste limité à O(1) en mémoire.

### Expérience à ×16

Les deux essais utilisent le scénario `stress-test` pendant 1 200 ticks (2 h simulées).
Le total attendu correspond à la somme des montées, des correspondances et des arrivées.
Le total traité est la somme des valeurs renvoyées par `drain()` avant la limitation de l’historique.

| Structure de publication | Événements attendus | Événements traités | Événements perdus |
|---|---:|---:|---:|
| `ConcurrentLinkedQueue` | 4 533 | 4 533 | 0 |
| `ArrayList` | 4 559 | 4 069 | 490 |

Avec l’`ArrayList`, 490 événements ont été perdus sans exception. Deux threads peuvent lire la même
taille et écrire à la même position, ce qui écrase un événement. Le résultat dépend de l’ordre
d’exécution des threads. Dans les deux essais, l’historique final contenait dix événements,
d’où l’importance de compter tous les événements traités pour détecter les pertes.

## Q13. Remplacer `parallelStream` — *concurrence : `ExecutorService`, `invokeAll`*

**Membre :** David Martinez

**Code :** `engine/Simulation` (`// FAIT Q13`, méthode `inParallel`), clé `engine.workerThreads` dans
`simulation.properties` et `Settings`. Test dans `engine/SimulationTest`.

### Réponse

Le moteur crée un seul `ExecutorService` à taille fixe dans le constructeur de `Simulation`, avec
`Executors.newFixedThreadPool(N)`, où N vaut `engine.workerThreads` (4 par défaut, de 1 à 64). Ses
threads sont des démons : un test qui appelle `tick()` sans `start()` ne bloque donc pas la fin de la JVM.
Quand le moteur s'arrête, le `finally` de `run()` ferme le pool avec `shutdownNow()`.
À chaque tick, `inParallel` découpe la liste en `min(N, taille)` tranches avec
`subList(i·n/N, (i+1)·n/N)`. Les tailles diffèrent d'au plus un élément, et aucun élément n'est oublié
ni compté deux fois. Chaque tranche devient un `Callable<Void>`. `invokeAll` les soumet toutes et ne
rend la main qu'une fois toutes terminées. Le moteur appelle ensuite `get()` sur chaque `Future`
pour relancer une exception levée dans une tâche, au lieu de la perdre en silence. Les trois phases
parallèles passent par là : les Uber, les descentes, puis les montées. Une phase ne commence donc
qu'après la fin de la précédente.
Aucune race ne réapparaît. Les listes découpées ne changent pas pendant une phase, car seul le moteur
les modifie, dans le bilan, et il attend dans `invokeAll`. Les accès partagés (places des bus,
demandes d'Uber, compteurs) restent protégés par les mêmes `compareAndSet` et atomiques qu'avant.

**Pourquoi la fin de `invokeAll` garantit la visibilité (*happens-before*) :** le contrat de
`ExecutorService` dit que tout ce qu'un thread fait avant de soumettre une tâche *happens-before*
le début de cette tâche. Il dit aussi que tout ce que la tâche fait *happens-before* le retour de
`Future.get()` dans un autre thread. `invokeAll` attend chaque `Future` de cette façon (et le moteur
rappelle `get()`). Cela donne deux garanties. Avant une phase, les workers voient tout ce que le moteur
vient d'écrire (bus déplacés, demandes rafraîchies). Après la phase, le moteur voit toutes les
écritures des workers : clients montés, Uber attribués. Il n'a pas besoin de `volatile` pour ça.
En pratique, la fin d'une tâche fait une écriture `volatile` sur l'état du `FutureTask`, et `get()`
fait la lecture correspondante.

**Complexité :** O(n) par phase pour n agents, comme avant. Découper la liste coûte O(N), car
`subList` est une vue et ne copie rien. Le pool occupe O(N) en mémoire, une seule fois.
**Alternative :** `parallelStream()` utilise le `ForkJoinPool` commun, partagé par toute la JVM.
Ce pool a autant de threads que de cœurs moins un, et le découpage y est récursif et caché. On ne
choisit ni le nombre de threads ni la façon de découper.

### Mesure sur `stress-test` en ×16

Le rythme visé est 20 × 16 = 320 ticks/s, soit un budget de 3,1 ms par tick. Chaque essai
part du même état, après 3 000 ticks. On mesure d'abord le coût brut d'un tick sur 1 000 ticks
appelés à la suite. Ensuite, on démarre le moteur en ×16 et on compte ses ticks pendant 10 s.
La machine a 8 cœurs, et chaque valeur de N a été mesurée trois fois. Environ 1 800 clients étaient présents.

| N | Rythme du moteur en ×16 | Coût brut d'un tick (3 essais) |
|--:|------------------------:|-------------------------------:|
| 1 | 320 ticks/s | 0,18 / 0,17 / 0,19 ms |
| 2 | 320 ticks/s | 0,17 / 0,53 / 0,21 ms |
| 4 | 320 ticks/s | 0,21 / 0,30 / 0,19 ms |
| 8 | 320 ticks/s | 0,22 / 0,23 / 0,17 ms |

**Constat :** N ne change rien. Le moteur tient le rythme visé dans les quatre cas, et le coût d'un
tick reste autour de 0,2 ms, sans tendance au-delà du bruit (un seul essai à 0,53 ms).
**Pourquoi :** le moteur n'est pas limité par le calcul. Un tick prend environ 0,2 ms sur un budget
de 3,1 ms, et le reste du temps le moteur dort dans `parkNanos`. Ajouter des threads ne peut donc pas
accélérer un rythme déjà atteint. Le travail d'un agent est aussi minuscule : la plupart des clients
attendent et leur mise à jour se résume à quelques lectures. Réveiller N threads et les attendre,
trois fois par tick, coûte autant que le travail gagné. Enfin, une partie du tick reste séquentielle,
peu importe N : bus, `refresh`, nouveaux clients et snapshot (loi d'Amdahl).

### Test (`SimulationTest`)

- **`rushHourNeverOverfillsBusesAndAccountsForEveryCustomer`** est maintenant paramétré avec
  N = 1, 3 et 8. Avec N = 1, il n'y a qu'une seule tâche. Avec N = 3, les 5 Uber donnent des tranches
  inégales. Avec N = 8, il y a plus de threads que d'Uber. Dans les trois cas, sur 5 000 ticks à
  l'heure de pointe, aucun véhicule ne dépasse sa capacité et chaque client est compté une fois
  (créés = en attente + en route + arrivés).

## Q15. Une ville en damier — *génération : tableau 2D*

**Membre :** David Martinez

**Code :** `map/RoadLayout` (`// FAIT Q15`, méthode `grid`), clé `city.roadLayout` dans
`simulation.properties` et `Settings.City`, scénario `damier.properties`. Tests dans `map/MapGeneratorTest`.

### Réponse

Avec `city.roadLayout = damier`, `RoadLayout.grid` place les intersections sur une grille de
`colonnes × rangées`, espacées de `city.intersectionSpacing()` et centrées dans la zone utile (entre
les `MARGIN`). Le tableau 2D `int[rangée][colonne]` donne l'indice de chaque intersection, ce qui
permet de trouver ses voisines sans calcul : (r, c+1) à droite et (r+1, c) en dessous. **Position ↔ indice :**
les intersections sont ajoutées rangée par rangée, donc `indice = r × colonnes + c`. Dans l'autre sens,
`r = indice / colonnes` et `c = indice % colonnes` (division entière). **Nombre de routes :** chaque rangée
a `c − 1` routes horizontales et chaque colonne a `r − 1` routes verticales, soit `r(c − 1) + c(r − 1)`
routes avant le retrait. Pour la ville par défaut (14 × 9), cela fait 9 × 13 + 14 × 8 = 229 routes.
Chaque intersection est décalée d'au plus `GRID_JITTER` = 8 px dans chaque axe. C'est bien moins que la moitié de
l'intervalle minimal (80 px), donc deux routes ne peuvent pas se croiser. **Bonus :** jusqu'à 10 %
des routes (`GRID_ROAD_REMOVAL_SHARE`) sont retirées au hasard. Après chaque retrait, un parcours en
largeur (`isConnected`) vérifie que la ville reste d'un seul morceau ; sinon la route est remise.
Rien d'autre n'a changé : les lignes de bus et la subdivision ne voient qu'une liste de points et une
liste de routes. Le mode fait partie du record `Settings.City`, donc l'empreinte de `MapStore`
change et la carte est régénérée.
**Complexité :** O(r·c) en temps et en mémoire pour la grille et le tableau 2D. Le retrait fait un BFS
O(V + E) pour chacune des 0,1·E routes candidates, soit O(E·(V + E)) = O((r·c)²). Pour 126 intersections,
c'est négligeable, et la génération ne se fait qu'une fois.

**Comparaison** (graine 42, mêmes réglages, 20 000 ticks = 2 000 minutes simulées, sans interface) :

| Ville | Intersections | Nœuds | Tronçons | Clients arrivés | Trajet moyen | Attente moyenne |
|-------|---------------|-------|----------|-----------------|--------------|-----------------|
| Organique | 80 | 811 | 917 | 1 213 | 92,9 min | 26,6 min |
| Damier | 126 | 738 | 819 | 1 213 | 118,6 min | 41,4 min |

Le damier a plus d'intersections, car elles sont exactement à l'intervalle minimal au lieu d'en être
au moins à cette distance. Il a pourtant moins de nœuds : ses routes sont courtes (environ 150 px), donc
elles sont découpées en moins de tronçons. Les trajets et les attentes sont plus longs, car on ne
peut aller que dans quatre directions. Un trajet en diagonale suit un escalier (distance de Manhattan,
jusqu'à √2 fois plus long en ligne droite). Les lignes de bus aussi sont plus longues, donc un bus repasse moins souvent au même arrêt.

### Test (`MapGeneratorTest`)

- Les tests existants (même graine = même ville, nœuds dans la carte, espacement, **ville connexe**,
  **routes qui ne se croisent pas**, longueur des tronçons, lignes de bus, correspondances) sont
  maintenant **paramétrés** et tournent sur les deux modes. Pour le damier, l'espacement toléré est
  `intervalle − 2 × GRID_JITTER`.
- **`gridHasRowsTimesColumnsIntersectionsAndStraightRoads`** : la grille a `r × c` intersections ;
  il reste entre 90 % et 100 % (exclu) des `r(c − 1) + c(r − 1)` routes ; la ville reste connexe ;
  chaque route est horizontale ou verticale (à `2 × GRID_JITTER` près).
- **`organicIsTheDefaultRoadLayout`** : le mode par défaut reste `organique`.
- `ScenariosRunTest` construit et fait tourner le nouveau scénario `damier`.
