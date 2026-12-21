# Réponses aux questions d'exploration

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

## 1.2 `CityMap` immuable

Une fois construite, la ville ne change plus : tous ses champs sont `final`, et `List.copyOf`
empêche d'y ajouter quoi que ce soit, même depuis la liste passée au constructeur. Plusieurs threads
peuvent donc la lire en même temps sans verrou. Le paquetage `ui` en profite : `MapRenderer` et
`SimulationPanel` la lisent sur l'EDT pendant que le moteur et les workers la lisent aussi.
Seule exception : `neighbors(id)` renvoie le tableau interne, que l'appelant ne doit pas modifier.

## 1.3 Arrêt, correspondance, terminus

- **Arrêt** : intersection où au moins une ligne s'arrête (`isStop`).
- **Correspondance** : arrêt desservi par 2 lignes ou plus (`isTransferStop`).
- **Terminus** : premier ou dernier nœud d'une ligne (`terminals`).

## 1.4 Nombre de nœuds et degré du nœud 0

Avec le scénario `defaut`, on a placé un point d’arrêt à la fin du constructeur de `CityMap`.
`nodes.size()` vaut **811** et `neighbors[0].length` vaut **5**. Le nœud 0 a donc 5 voisins.

## 2.1 Chargement du scénario `gros-bus`

1. Au clic sur « Lancer », `ScenarioChooser.choose()` appelle `Scenarios.load("gros-bus")`.
2. `Scenarios.load()` ouvre `gros-bus.properties` avec `Resources.open()`.
3. `Settings.withOverrides()` lit les valeurs de `src/main/resources/simulation.properties`,
   puis applique celles du scénario. Seule la capacité change, de 5 à 40 places par bus.
4. `Settings.from()` vérifie les valeurs avec `Keys` et crée les réglages.

## 2.2 Scénarios lus comme ressources

`Resources.open` utilise `getResourceAsStream` : le fichier est cherché dans le classpath, pas dans
le dossier de travail. Avec le bouton Play, le dossier de travail peut changer, mais la ressource est
toujours trouvée (même dans un `.jar`).

## 2.3 Un bus sans place

On a lancé un scénario avec `fleet.busCapacity = 0`. `Keys.check()` a bloqué le démarrage
avec le message `fleet.busCapacity = 0 : hors plage [1 .. 100]`. On sait tout de suite quelle
valeur corriger au lieu de chercher pourquoi aucun client ne monte dans le bus.

## 3.1 La `PriorityQueue` de `ShortestPath.find`

Elle donne toujours le nœud le moins cher à explorer en premier. Chaque `Entry` contient un nœud
et le coût total pour l'atteindre depuis une source.

## 3.2 Entrées périmées dans `ShortestPath.find`

Quand on trouve un chemin moins cher vers un nœud déjà dans la file, on ajoute une **nouvelle**
entrée sans retirer l'ancienne. L'ancienne est alors périmée : son coût est plus grand que celui de
`cost.get(node)`. On l'ignore quand elle sort (`head.cost() > cost.get(...)` → `continue`).
Une `PriorityQueue` n'a pas d'opération pour baisser une priorité. `remove(objet)` coûte O(n), alors
qu'ignorer une entrée en sortant coûte O(1). Le prix à payer : la file peut contenir plusieurs entrées
pour un même nœud.

## 3.3 Les trois utilisations de `ShortestPath`

| Utilisation | Un nœud | Le coût d'un pas |
|---|---|---|
| `BusLinePlanner.drawCandidate` (tracer une ligne) | une intersection (`Integer`) | la longueur de la route, plus chère si d'autres lignes l'empruntent déjà |
| `TripPlanner.planByBus` (trajet en bus) | un `Boarding` (arrêt, ligne) | minutes de trajet + minute d'arrêt, ou `transferMinutes` pour changer de ligne |
| `Roads.fastestRoute` (route d'un Uber) | un nœud du réseau routier (`Integer`) | 1 minute par tronçon |

## 3.4 Complexité de `ShortestPath.find`

Soit V nœuds et E pas. Chaque pas peut ajouter une entrée dans la `PriorityQueue`, donc la file
contient au plus V + E entrées. Chaque `add` et chaque `poll` coûtent O(log(V + E)). Le temps total est
donc O((V + E) log V), car log E ≤ 2 log V. La mémoire est O(V + E) : les `HashMap` `cost` et `previous`, plus la file,
qui garde aussi les entrées périmées. La recherche s'arrête dès la première cible : en pratique,
elle explore souvent moins que tout le graphe.

## 4.1 Le `Boarding`

Un `Boarding` (record de `BusNetwork`) veut dire « à cet arrêt, sur cette ligne ». Si le nœud n'était
que l'arrêt, Dijkstra ne saurait pas dans quel bus est le client, donc il ne pourrait pas faire payer
une correspondance. Exemple : de A à C, la ligne 14 met 12 min sans changement, et la ligne 29 jusqu'à
B puis la ligne 63 jusqu'à C mettent 10 min. Avec des nœuds-arrêts, le chemin à 10 min gagne. Avec
`transferMinutes = 5`, le changement à B coûte 5 min de plus (15 min), donc le trajet direct gagne.

## 4.2 De `Boarding` à `BusRide`

`TripPlanner.toRides` parcourt le chemin et regarde quand la ligne change entre deux `Boarding`
consécutifs. À chaque changement, il ferme une `BusRide` (ligne, premier arrêt, dernier arrêt) et
en ouvre une nouvelle. À la fin, il ferme la dernière. Une `BusRide` par ligne empruntée.

## 4.3 `Ride` est `sealed`

`Ride` n'autorise que `BusRide` et `UberRide`. Le compilateur le sait, donc le `switch` de
`Snapshot` (création des `CustomerView`) n'a pas besoin de `default` et signale un cas oublié.

## 4.4 Les tarifs en cents dans un `long`

Un `double` ne représente pas exactement la plupart des montants décimaux (0,10 $, 0,60 $…). Les
erreurs d'arrondi s'additionnent : en Java, additionner `0.1` dix fois donne `0.9999999999999999`
et non `1.0`. Les revenus, qui cumulent des milliers de courses, finiraient faux, et une égalité
comme `total == 1.0` échouerait. En cents dans un `long`, chaque addition est exacte. On arrondit
une seule fois, à la conversion (`Fares.cents` et `uberRideCents`, avec `Math.round`).

## 5.1 Le bus au terminus

À son arrivée au terminus, le bus s’arrête pendant 10 ticks, soit une minute simulée.
`Bus.update()` décompte ce temps, puis appelle `departToNextNode()`. Comme le prochain indice
sortirait de la ligne, le bus inverse sa direction avec `direction = -direction` et repart
vers le nœud précédent. Pendant l’arrêt, `isHeadingTo()` tient déjà compte du sens du retour.

## 5.2 Les états d’un client

Chaque client commence en `WAITING`. Le chemin jusqu’à la montée dépend du véhicule.

```text
Bus     WAITING ── tryToBoard() ───────────────────────────► IN_TRANSIT
Uber    WAITING ── tryClaim() ──► ASSIGNED ── pickedUp() ──► IN_TRANSIT

Après la course
IN_TRANSIT ── finishRide() ──┬──► WAITING   (correspondance)
                             └──► ARRIVED   (destination finale)
```

Pour le bus, le client appelle `tryToBoard()` dans `boardIfPossible()`. Il monte seulement
si le bus dessert sa ligne, va dans le bon sens et a une place libre. L’Uber réserve le client
avec `tryClaim()`, directement ou par `UberRequests.claimOldest()` en mode FIFO. Le client reste
en `ASSIGNED` jusqu’à ce que l’Uber appelle `pickedUp()`.

À la descente du bus, le client appelle `finishRide()` depuis `getOffAtLastStop()`.
En voiture, `Uber.arrive()` appelle `droppedOff()`, qui déclenche `finishRide()`.

## 5.3 Pourquoi utiliser la composition ?

`Bus` et `Uber` ont chacun un objet `Movement` qui gère leur position et leur déplacement entre deux nœuds.
Le bus choisit le prochain nœud selon sa ligne et l’Uber selon sa route. Les deux utilisent ensuite
`headTo()` et `step()`. On peut donc tester `Movement` seul et le réutiliser dans une autre classe.
Si le déplacement était codé dans une classe mère `Vehicle`, il faudrait hériter de cette classe
pour réutiliser ce code, ce qui empêcherait de choisir une autre classe mère en Java.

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

## 5.5 Deux Uber pour un même client

Si la vérification et la réservation étaient séparées, deux Uber pourraient accepter la même demande.
L’Uber A lit `WAITING`, puis B lit aussi `WAITING` avant que A ait réservé le client.
A écrit `ASSIGNED`, puis B fait la même chose. Les deux partent chercher le même client.

Dans `Customer.tryClaim()`, `compareAndSet(WAITING, ASSIGNED)` vérifie et change l’état en une seule
opération. Le premier Uber obtient `true`. Le second obtient `false` et peut essayer une autre demande.

## 5.6 Le rôle de `VehicleView` et `CustomerView`

`VehicleView` donne notamment la position précédente et actuelle du véhicule et le nombre de passagers.
`CustomerView` indique où le client attend, depuis quand et quel véhicule ou quelle ligne il attend.
`Snapshot.capture()` regroupe ces données immuables à la fin du tick. Si l’interface lisait directement
un bus pendant sa mise à jour, elle pourrait afficher sa nouvelle position avec son ancien nombre de passagers.

## 6.1 Pourquoi `compteur++` perd des mises à jour

`compteur++` n'est pas une seule opération, mais trois étapes : **lire** la valeur, **ajouter 1**,
**écrire** le résultat. Avec deux threads et `compteur = 5` : A lit 5, B lit 5, A écrit 6, B écrit 6.
Il y a eu deux incréments, mais le compteur vaut 6 au lieu de 7 : l'incrément de A est perdu.
Rien n'empêche un autre thread de passer entre la lecture et l'écriture. C'est pourquoi `Metrics`
utilise des `LongAdder`, dont l'incrément est atomique.

## 6.2 `LongAdder` ou `AtomicLong`

Beaucoup de threads incrémentent, l'interface lit rarement : `LongAdder` répartit les écritures sur
plusieurs cellules, sans répéter un CAS qui échoue. `AtomicLong` est meilleur quand on lit souvent ou
qu'il faut un `compareAndSet`/`accumulateAndGet`, comme `longestWaitTicks` dans `Metrics`.

## 6.3 Expérience avec les compteurs en parallèle

Avec `LongAdder`, `MetricsRaceTest` et `BoardingRaceTest` passent. Dans une copie, on a remplacé
`delivered` par un `long`. Le test `noLostUpdates()` a compté **631 320 arrivées sur 800 000**.
Deux threads peuvent lire le même nombre et écrire le même résultat avec `delivered++`.
`BoardingRaceTest` passe toujours, car `Bus` garde son `AtomicInteger` pour les places.
En revenant au `LongAdder`, on retrouve les 800 000 arrivées.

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

En mode FIFO, `UberRequests.claimOldest()` synchronise le retrait des demandes. Les clients publient
leurs événements dans une `ConcurrentLinkedQueue` que le moteur vide avec `eventLog.drain()` au début du bilan.

## 7.2 Le rythme de `Simulation.run()`

Le moteur ajoute à `nextTick` la durée prévue d’un tick. À 20 ticks par seconde en vitesse ×1,
cela donne 50 ms. Si le calcul prend 30 ms, `LockSupport.parkNanos()` attend les 20 ms restantes.
En cas de retard, le moteur enchaîne les ticks sans attendre. Si le retard dépasse 250 ms
(`MAX_LAG_NANOS`), il repart de l’heure actuelle pour éviter de rattraper tout le retard.

## 7.3 Le rythme affiché dans le tableau de bord

Environ une fois par seconde, `DashboardPanel.refresh()` divise le nombre de ticks écoulés
depuis la dernière mesure par le temps réel écoulé en secondes. La cible vaut
`ticksPerSecond() × speed()`. Par exemple, à 20 ticks/s en ×4, la cible est de 80 ticks/s.
Si le rythme reste sous la cible hors pause, la simulation avance plus lentement que prévu.

## 7.4 Les threads qui exécutent le code des clients

Pendant 40 ticks du scénario `stress-test` lancé sans fenêtre avec le débogueur Java, le point d’arrêt
sur `Customer.update()` ne s’est jamais déclenché. Dans cette version, `Simulation.tick()` appelle
directement `getOffIfArrived()` puis `boardIfPossible()`. Les points d’arrêt sur ces deux méthodes ont été atteints par
`simulation-engine` et par les threads `ForkJoinPool.commonPool-worker-1` à `worker-5`.
Les threads `main` et `AWT-EventQueue-0` étaient aussi présents. Ce dernier s’occupait de l’interface Swing.

## 7.5 Les données partagées

Le moteur et les threads du pool se partagent les tâches des clients et des Uber.
L’interface Swing utilise son propre thread, appelé EDT.

| Donnée | Qui écrit ? | Qui lit ? | Protection |
|---|---|---|---|
| `Bus.passengers` | Les clients qui montent ou descendent | Les clients qui veulent monter et le moteur au bilan | `AtomicInteger` avec `compareAndSet` à la montée et `decrementAndGet` à la descente |
| `Customer.state` | Les tâches des clients et des Uber | Les tâches des clients, les Uber et le moteur | `AtomicReference` avec `compareAndSet` pour réserver le client |
| Compteurs de `Metrics` | Les tâches des clients et des Uber, et le moteur pour les nouveaux clients | Le moteur dans `Snapshot.capture()` | `LongAdder` pour les totaux et `AtomicLong` pour la plus longue attente |
| `Simulation.snapshot` | Le moteur en fin de tick | L’EDT pour la carte et le tableau de bord | Référence `volatile` et contenu immuable |
| `Simulation.speed` | L’EDT lors d’un clic sur une vitesse | Le moteur pour la durée du tick et l’EDT pour l’affichage | `volatile` |
| `Simulation.paused` | L’EDT lors d’un clic sur Pause ou Reprendre | Le moteur dans `run()` et l’EDT pour le bouton | `volatile` |

## 7.6 Pourquoi `volatile` suffit pour le snapshot

Le moteur construit un `Snapshot` complet avant de le publier dans le champ `volatile`.
Quand l’interface lit cette référence, elle voit aussi les données préparées avant la publication.
Comme le contenu est immuable, elle peut finir de l’afficher même si le moteur publie le tick suivant.
Sans `volatile`, elle pourrait continuer à lire une ancienne référence. Si le contenu était modifiable,
elle pourrait lire un mélange de données de deux ticks.

## 8.1 Pourquoi garder une image de la ville ?

Les routes, les lignes et les arrêts restent fixes. `MapRenderer.render()` les dessine dans une image
que `SimulationPanel.paintComponent()` réutilise tant que le panneau garde la même taille.
Seuls les véhicules et les clients en attente sont redessinés par-dessus. Redessiner 1 000 tronçons
60 fois par seconde demanderait 60 000 tracés par seconde et risquerait de ralentir l’affichage.

## 8.2 Le mouvement entre deux ticks

À 20 ticks par seconde, le moteur met à jour les positions toutes les 50 ms.
Entre deux ticks, `SimulationPanel.drawVehicles()` calcule la fraction de temps écoulée depuis
la publication du snapshot avec `alpha = (System.nanoTime() - snapshot.publishedAtNanos()) / snapshot.tickPeriodNanos()`.
La division se fait en `double` et `Math.clamp()` limite le résultat entre 0 et 1.
Après 25 ms, `alpha` vaut 0,5. Le véhicule est dessiné à mi-chemin entre sa position précédente
et sa position actuelle, ce qui rend le mouvement plus fluide.

## 8.3 Le rafraîchissement du tableau de bord

Le constructeur de `DashboardPanel` appelle `refresh()` une première fois. Ensuite, le `Timer` Swing
créé dans `MainWindow` appelle `dashboard.refresh()` sur l’EDT toutes les 16 ms environ, soit près de
60 fois par seconde. L’affichage peut donc se rafraîchir plusieurs fois pendant un même tick.

## 8.4 Ajouter une statistique à l’écran

Pour afficher la plus longue attente, `Metrics.recordBoarding()` met à jour le record à chaque montée.
À la fin du tick, `Snapshot.capture()` lit `metrics.longestWaitMinutes()` et place cette valeur dans
`Snapshot.Stats`. Enfin, `StudentPanel.refresh()` récupère `snapshot.stats()` et appelle `longestWait()`
pour afficher le résultat dans « Vos fonctionnalités ». Une nouvelle statistique suivrait le même chemin.

## 9.1 L’espacement des intersections

En mode organique, `RoadLayout.sampleIntersections()` essaie 30 000 positions au hasard.
Il rejette tout point trop proche d’une intersection déjà retenue. La distance minimale,
fixée à 150 pixels par défaut dans `city.intersectionSpacing`, empêche les amas.

## 9.2 Les routes et les tests de la carte

`RoadLayout.gabrielGraph()` relie A et B si aucune autre intersection ne se trouve
strictement à l’intérieur du cercle de diamètre AB.

Dans `MapGeneratorTest`, on vérifie les deux types de villes.

- `graphIsConnected()` part du nœud 0 et parcourt les voisins en largeur avec `reachableFrom()`.
  Le nombre de nœuds visités doit être égal à `map.nodeCount()`.
- `roadsNeverCrossOutsideIntersections()` compare les tronçons qui n’ont aucun sommet en commun.
  `properlyIntersect()` utilise les produits vectoriels pour vérifier qu’ils ne se croisent pas.

## 9.3 Régénération de `transit.db`

`MapStore.loadOrGenerate` calcule une **empreinte** : `"v" + SCHEMA_VERSION + " seed=" + seed + " " + city`
(le `toString` du record `Settings.City`). Elle est comparée à celle qui est rangée dans la table
`meta`. Si elles diffèrent, la carte est régénérée et réenregistrée. C'est le cas si le fichier
n'existe pas, s'il n'a pas de table `meta`, ou si la version du schéma, la graine ou une clé `city.*`
a changé. Sinon, la carte est seulement lue dans la base.

## 9.4 Aucun accès à SQLite pendant la simulation

SQLite n'est utilisée qu'au démarrage, dans `Main` : `MapStore.loadOrGenerate` charge la ville
en mémoire dans une `CityMap` immuable, puis `CityReport.print` fait les statistiques (Q9).
Ensuite, le moteur ne lit que la `CityMap`. Un accès disque coûte des millisecondes, alors qu'un
tick doit durer moins de 50 ms (20 ticks/s), et les clients sont évalués en parallèle sur plusieurs
threads. Lire la base à chaque voisin ou à chaque trajet ralentirait tout et demanderait de gérer
des connexions partagées entre threads. Comme la ville ne change pas pendant la simulation, la RAM
suffit : « SQLite pour le froid, la RAM pour le chaud ».

## 10.1 Les dépendances entre les neuf paquetages

Une flèche signifie « utilise ».

```mermaid
flowchart TD
    ui --> engine & agent & trip & model & settings
    engine --> agent & metrics & trip & model & settings
    agent --> metrics & trip & model
    metrics --> model
    trip --> graph & model & settings
    map --> graph & model & settings
```

Aucune flèche ne pointe vers `ui` parce que le moteur publie un `Snapshot` que l’interface
vient lire. On peut donc tester `Simulation` sans ouvrir de fenêtre.

## 10.2 Deux classes à comparer

`Fares` est facile à lire. Ses méthodes sont courtes et leurs noms précisent les unités.
Par exemple, `uberRideCents()` renvoie le prix d’une course en cents.

`Customer` est plus difficile à suivre, car elle gère les déplacements, les paiements et le journal.
Pour respecter la règle « une classe = une idée », on pourrait séparer la facturation du trajet.

## 10.3 Ajouter des vélos en libre-service

On ajouterait `BikeRide` aux trajets permis par `Ride`. `TripPlanner` calculerait le chemin
entre deux stations avec `Roads.fastestRoute()`.

Une classe `BikeStation` gérerait les vélos et les places libres. `Customer` emprunterait
un vélo, se déplacerait avec `Movement`, puis rendrait le vélo à destination.

`CustomerSpawner` proposerait ces trajets et `Fares` calculerait le prix. On ajouterait aussi
le mode vélo à `CustomerView.Mode` et à `Snapshot.view()` pour afficher les cyclistes.
