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

## Q11. Le journal des événements

**Membre** — Michael (2591398-MichMV)

**Code** — `engine/Event`, `engine/EventLog`, `agent/Customer`, `engine/Simulation`, `engine/Snapshot`,
`ui/StudentPanel` et `ui/DashboardPanel`. Tests dans `engine/EventLogTest`.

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
