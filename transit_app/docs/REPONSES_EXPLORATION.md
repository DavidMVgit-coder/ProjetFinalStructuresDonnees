# Réponses aux questions d'exploration

## 3.2 Entrées périmées dans `ShortestPath.find`

Quand on trouve un chemin moins cher vers un nœud déjà dans la file, on ajoute une **nouvelle**
entrée sans retirer l'ancienne. L'ancienne est alors périmée : son coût est plus grand que celui de
`cost.get(node)`. On l'ignore quand elle sort (`head.cost() > cost.get(...)` → `continue`).
Une `PriorityQueue` n'a pas d'opération pour baisser une priorité. `remove(objet)` coûte O(n), alors
qu'ignorer une entrée en sortant coûte O(1). Le prix à payer : la file peut contenir plusieurs entrées
pour un même nœud.

## 4.4 Les tarifs en cents dans un `long`

Un `double` ne représente pas exactement la plupart des montants décimaux (0,10 $, 0,60 $…). Les
erreurs d'arrondi s'additionnent : en Java, additionner `0.1` dix fois donne `0.9999999999999999`
et non `1.0`. Les revenus, qui cumulent des milliers de courses, finiraient faux, et une égalité
comme `total == 1.0` échouerait. En cents dans un `long`, chaque addition est exacte. On arrondit
une seule fois, à la conversion (`Fares.cents` et `uberRideCents`, avec `Math.round`).

## 9.3 Régénération de `transit.db`

`MapStore.loadOrGenerate` calcule une **empreinte** : `"v" + SCHEMA_VERSION + " seed=" + seed + " " + city`
(le `toString` du record `Settings.City`). Elle est comparée à celle qui est rangée dans la table
`meta`. Si elles diffèrent, la carte est régénérée et réenregistrée. C'est le cas si le fichier
n'existe pas, s'il n'a pas de table `meta`, ou si la version du schéma, la graine ou une clé `city.*`
a changé. Sinon, la carte est seulement lue dans la base.

## 3.4 Complexité de `ShortestPath.find`

Soit V nœuds et E pas. Chaque pas peut ajouter une entrée dans la `PriorityQueue`, donc la file
contient au plus V + E entrées. Chaque `add` et chaque `poll` coûtent O(log(V + E)). Le temps total est
donc O((V + E) log V), car log E ≤ 2 log V. La mémoire est O(V + E) : les `HashMap` `cost` et `previous`, plus la file,
qui garde aussi les entrées périmées. La recherche s'arrête dès la première cible : en pratique,
elle explore souvent moins que tout le graphe.

## 6.1 Pourquoi `compteur++` perd des mises à jour

`compteur++` n'est pas une seule opération, mais trois étapes : **lire** la valeur, **ajouter 1**,
**écrire** le résultat. Avec deux threads et `compteur = 5` : A lit 5, B lit 5, A écrit 6, B écrit 6.
Il y a eu deux incréments, mais le compteur vaut 6 au lieu de 7 : l'incrément de A est perdu.
Rien n'empêche un autre thread de passer entre la lecture et l'écriture. C'est pourquoi `Metrics`
utilise des `LongAdder`, dont l'incrément est atomique.

## 9.4 Aucun accès à SQLite pendant la simulation

SQLite n'est utilisée qu'au démarrage, dans `Main` : `MapStore.loadOrGenerate` charge la ville
en mémoire dans une `CityMap` immuable, puis `CityReport.print` fait les statistiques (Q9).
Ensuite, le moteur ne lit que la `CityMap`. Un accès disque coûte des millisecondes, alors qu'un
tick doit durer moins de 50 ms (20 ticks/s), et les clients sont évalués en parallèle sur plusieurs
threads. Lire la base à chaque voisin ou à chaque trajet ralentirait tout et demanderait de gérer
des connexions partagées entre threads. Comme la ville ne change pas pendant la simulation, la RAM
suffit : « SQLite pour le froid, la RAM pour le chaud ».

## 1.1 Les voisins d'un nœud dans `CityMap`

`CityMap.neighbors` est un `int[][]` : la case `neighbors[id]` est un tableau qui contient les
numéros des voisins du nœud `id`. `neighbors(id)` le renvoie directement, en O(1).
`buildAdjacency` le construit en deux passes sur les tronçons (`Edge`) :
1. **Compter** : pour chaque tronçon (a, b), on fait `degree[a]++` et `degree[b]++`. On alloue
   ensuite chaque ligne à la taille exacte : `new int[degree[i]]`.
2. **Remplir** : on relit les tronçons et on range b dans la ligne de a et a dans la ligne de b
   (la route est à double sens). Le tableau `fill` indique la prochaine case libre de chaque ligne.

Avec une `List<List<Integer>>`, chaque voisin serait un objet `Integer` (boxing) rangé dans une
`ArrayList` qui grossit au besoin, avec de la place perdue. Le `int[][]` prend moins de mémoire,
il est plus rapide à parcourir (Dijkstra appelle `neighbors` des milliers de fois) et on ne peut
pas y ajouter d'éléments après coup, ce qui va avec l'immuabilité de `CityMap`.

## 5.4 La boucle de `Bus.tryBoard()`

`passengers` est un `AtomicInteger`. La boucle lit le nombre de passagers (`seated`) et renvoie
`false` si le bus est plein. Sinon, `compareAndSet(seated, seated + 1)` écrit `seated + 1`
**seulement si** la valeur vaut encore `seated`. Si un autre thread l'a changée entre-temps,
l'appel échoue et on recommence la boucle avec la nouvelle valeur.

Avec `if (passengers < capacity) passengers++;`, le test et l'incrément sont deux étapes
séparées. Avec `capacity = 50`, 49 passagers à bord et deux clients A et B traités en parallèle
(`customers.parallelStream()` dans `Simulation.tick()`) :
1. A lit 49 : 49 < 50, il peut monter.
2. B lit 49 : 49 < 50, il peut monter aussi.
3. A incrémente : 50.
4. B incrémente : 51.

Le bus a 51 passagers pour 50 places. Avec `compareAndSet`, le premier qui écrit gagne (49 → 50).
Le second échoue, relit 50, voit que le bus est plein et renvoie `false` : il attend le bus suivant.

## 7.1 Les 4 phases d'un tick

`Simulation.tick()` incrémente `tick`, puis :
1. **Bus**, un par un : `bus.update(tick)` fait avancer chaque bus, puis `busStops.refresh(buses)`
   note quels bus sont arrêtés à quel arrêt.
2. **Uber**, en parallèle : `uberRequests.refresh(customers)` liste les clients qui attendent un
   Uber, puis `ubers.parallelStream()` lance `Uber.update`. Les Uber libres se disputent les
   demandes avec `Customer.tryClaim()`.
3. **Clients**, en parallèle et en deux temps : `getOffIfArrived` pour tout le monde, puis
   `boardIfPossible`. Tout le monde descend avant que quiconque monte, donc les places libérées
   sont disponibles dans le même tick.
4. **Bilan**, un par un : on retire les clients `ARRIVED`, on ajoute les nouveaux clients de
   `spawner.nextTrips()`, puis `publishSnapshot()` publie une image pour l'interface.

Les phases 2 et 3 sont parallèles parce qu'il y a beaucoup d'Uber et surtout beaucoup de clients,
et que chacun ne modifie que son propre état. Les seuls accès partagés sont protégés :
`Bus.tryBoard()` et `alight()` (`AtomicInteger`), `Customer.tryClaim()` (atomique) et `Metrics`
(`LongAdder`). La phase 1 reste séquentielle : il y a peu de bus, et `busStops.refresh` doit voir
les bus une fois **tous** déplacés. La phase 4 modifie la liste `customers`, une `ArrayList` qui
n'est pas faite pour être modifiée par plusieurs threads, et le snapshot doit être pris une fois
tout le tick terminé. Chaque `parallelStream().forEach` attend la fin de tous ses éléments avant
de passer à la suite, ce qui sépare les phases.

## 1.3 Arrêt, correspondance, terminus

- **Arrêt** : intersection où au moins une ligne s'arrête (`isStop`).
- **Correspondance** : arrêt desservi par 2 lignes ou plus (`isTransferStop`).
- **Terminus** : premier ou dernier nœud d'une ligne (`terminals`).

## 2.2 Scénarios lus comme ressources

`Resources.open` utilise `getResourceAsStream` : le fichier est cherché dans le classpath, pas dans
le dossier de travail. Avec le bouton Play, le dossier de travail peut changer, mais la ressource est
toujours trouvée (même dans un `.jar`).

## 3.1 La `PriorityQueue` de `ShortestPath.find`

Elle donne toujours le nœud le moins cher à explorer en premier. Chaque `Entry` contient un nœud
et le coût total pour l'atteindre depuis une source.

## 4.3 `Ride` est `sealed`

`Ride` n'autorise que `BusRide` et `UberRide`. Le compilateur le sait, donc le `switch` de
`Snapshot` (création des `CustomerView`) n'a pas besoin de `default` et signale un cas oublié.

## 6.2 `LongAdder` ou `AtomicLong`

Beaucoup de threads incrémentent, l'interface lit rarement : `LongAdder` répartit les écritures sur
plusieurs cellules, sans répéter un CAS qui échoue. `AtomicLong` est meilleur quand on lit souvent ou
qu'il faut un `compareAndSet`/`accumulateAndGet`, comme `longestWaitTicks` dans `Metrics`.
